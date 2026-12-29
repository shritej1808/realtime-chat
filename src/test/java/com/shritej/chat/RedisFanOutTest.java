package com.shritej.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.web.client.RestClient;

/**
 * Two app instances sharing Redis (bus=redis) and one database: a message sent to instance A must reach a client on
 * instance B, and presence must be shared. Runs only when REDIS_HOST is set (CI provides a Redis service container).
 */
@EnabledIfEnvironmentVariable(named = "REDIS_HOST", matches = ".+")
class RedisFanOutTest {
    private static ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(ChatApplication.class).run("--server.port=0", "--chat.bus=redis",
                "--spring.autoconfigure.exclude=", "--spring.datasource.url=jdbc:h2:mem:shared;DB_CLOSE_DELAY=-1",
                "--spring.jpa.hibernate.ddl-auto=update", "--spring.data.redis.host=" + System.getenv("REDIS_HOST"));
    }

    @Test
    void messagesAndPresenceCrossInstances() throws Exception {
        try (var a = start(); var b = start()) {
            int pa = ((ServletWebServerApplicationContext) a).getWebServer().getPort();
            int pb = ((ServletWebServerApplicationContext) b).getWebServer().getPort();
            String token = (String) RestClient.create("http://localhost:" + pa).post().uri("/api/auth/register")
                    .body(Map.of("username", "redis" + System.nanoTime() % 100000, "password", "s3cret-pass")).retrieve().body(Map.class).get("token");
            StompTestClient onB = new StompTestClient(pb, token);
            var msgs = onB.subscribe("/topic/rooms/1");
            var presence = onB.subscribe("/topic/rooms/1/presence");
            StompTestClient onA = new StompTestClient(pa, token);
            onA.subscribe("/topic/rooms/1");
            onA.send("/app/rooms/1/send", Map.of("text", "hello from instance A"));
            assertThat(msgs.poll(5, TimeUnit.SECONDS)).containsEntry("text", "hello from instance A");
            Map<String, Object> p = presence.poll(5, TimeUnit.SECONDS);
            assertThat(p).isNotNull();
            onA.disconnect();
            onB.disconnect();
        }
    }
}
