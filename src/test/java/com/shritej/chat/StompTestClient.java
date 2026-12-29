package com.shritej.chat;

import java.lang.reflect.Type;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/** Test helper: connect with a JWT and collect messages per destination into blocking queues. */
public class StompTestClient {
    private final StompSession session;

    public StompTestClient(int port, String token) throws Exception {
        WebSocketStompClient c = new WebSocketStompClient(new StandardWebSocketClient());
        c.setMessageConverter(new MappingJackson2MessageConverter());
        StompHeaders h = new StompHeaders();
        if (token != null) h.add("Authorization", "Bearer " + token);
        session = c.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), h, new StompSessionHandlerAdapter() {})
                .get(5, TimeUnit.SECONDS);
    }

    public BlockingQueue<Map<String, Object>> subscribe(String destination) throws InterruptedException {
        BlockingQueue<Map<String, Object>> q = new LinkedBlockingQueue<>();
        session.subscribe(destination, new StompFrameHandler() {
            public Type getPayloadType(StompHeaders headers) { return Map.class; }
            @SuppressWarnings("unchecked")
            public void handleFrame(StompHeaders headers, Object payload) { q.add((Map<String, Object>) payload); }
        });
        Thread.sleep(300);   // let the SUBSCRIBE reach the broker before sending
        return q;
    }

    public void send(String destination, Object payload) { session.send(destination, payload); }

    public void disconnect() { session.disconnect(); }
}
