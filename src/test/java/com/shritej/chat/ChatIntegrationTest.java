package com.shritej.chat;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ChatIntegrationTest {
    @LocalServerPort int port;
    @Autowired TestRestTemplate http;
    @Autowired ObjectMapper json;

    @org.junit.jupiter.api.BeforeEach
    void jdkHttpClient() {   // the default HttpURLConnection factory can't read 401 bodies on streamed POSTs
        http.getRestTemplate().setRequestFactory(new org.springframework.http.client.JdkClientHttpRequestFactory());
    }

    String register(String user) {
        var r = http.postForEntity("/api/auth/register", Map.of("username", user, "password", "s3cret-pass"), Map.class);
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return (String) r.getBody().get("token");
    }

    HttpHeaders bearer(String t) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(t);
        return h;
    }

    long generalRoom(String token) throws Exception {
        String body = http.exchange("/api/rooms", HttpMethod.GET, new HttpEntity<>(bearer(token)), String.class).getBody();
        for (var n : json.readTree(body)) if (n.get("name").asText().equals("general")) return n.get("id").asLong();
        throw new IllegalStateException("no general room");
    }

    @Test
    void authRules() {
        String u = "u" + UUID.randomUUID().toString().substring(0, 6);
        register(u);
        assertThat(http.postForEntity("/api/auth/register", Map.of("username", u, "password", "s3cret-pass"), Map.class).getStatusCode().value()).isEqualTo(409);
        assertThat(http.postForEntity("/api/auth/login", Map.of("username", u, "password", "wrong-pass"), Map.class).getStatusCode().value()).isEqualTo(401);
        assertThat(http.postForEntity("/api/auth/login", Map.of("username", u, "password", "s3cret-pass"), Map.class).getBody()).containsKey("token");
        assertThat(http.postForEntity("/api/auth/register", Map.of("username", "x", "password", "short"), Map.class).getStatusCode().value()).isEqualTo(400);
        assertThat(http.getForEntity("/api/rooms", String.class).getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void messagesPresenceTypingHistoryAndRateLimit() throws Exception {
        String asha = register("asha" + UUID.randomUUID().toString().substring(0, 4));
        String ravi = register("ravi" + UUID.randomUUID().toString().substring(0, 4));
        long room = generalRoom(asha);

        StompTestClient a = new StompTestClient(port, asha), r = new StompTestClient(port, ravi);
        var presence = a.subscribe("/topic/rooms/" + room + "/presence");
        var aMsgs = a.subscribe("/topic/rooms/" + room);
        var rMsgs = r.subscribe("/topic/rooms/" + room);
        var typing = a.subscribe("/topic/rooms/" + room + "/typing");
        var rErrors = r.subscribe("/user/queue/errors");

        Map<String, Object> p = null;
        for (int i = 0; i < 5; i++) {
            var next = presence.poll(2, TimeUnit.SECONDS);
            if (next == null) break;
            p = next;
        }
        assertThat((java.util.List<?>) p.get("online")).hasSize(2);

        r.send("/app/rooms/" + room + "/typing", Map.of());
        assertThat(typing.poll(3, TimeUnit.SECONDS)).containsEntry("roomId", (int) room);

        r.send("/app/rooms/" + room + "/send", Map.of("text", "  hello <b>team</b>  "));
        var got = aMsgs.poll(3, TimeUnit.SECONDS);
        assertThat(got).containsEntry("text", "hello <b>team</b>");
        assertThat(rMsgs.poll(3, TimeUnit.SECONDS)).isNotNull();

        String history = http.exchange("/api/rooms/" + room + "/messages", HttpMethod.GET, new HttpEntity<>(bearer(asha)), String.class).getBody();
        assertThat(history).contains("hello <b>team</b>");

        r.send("/app/rooms/" + room + "/send", Map.of("text", "two"));
        r.send("/app/rooms/" + room + "/send", Map.of("text", "three"));
        r.send("/app/rooms/" + room + "/send", Map.of("text", "four (over the limit)"));
        assertThat(rErrors.poll(3, TimeUnit.SECONDS).get("error").toString()).startsWith("Slow down");

        r.disconnect();
        Map<String, Object> after = presence.poll(3, TimeUnit.SECONDS);
        while (after != null && ((java.util.List<?>) after.get("online")).size() != 1) after = presence.poll(3, TimeUnit.SECONDS);
        assertThat(after).isNotNull();
        a.disconnect();
    }

    @Test
    void websocketRejectsMissingOrBadToken() {
        assertThatThrownBy(() -> new StompTestClient(port, null)).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> new StompTestClient(port, "not-a-jwt")).isInstanceOf(Exception.class);
    }
}
