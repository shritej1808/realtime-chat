package com.shritej.chat.realtime;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "chat.bus", havingValue = "local", matchIfMissing = true)
public class LocalChatBus implements ChatBus {
    private final SimpMessagingTemplate broker;

    public LocalChatBus(SimpMessagingTemplate broker) { this.broker = broker; }

    public void publish(String destination, Object payload) { broker.convertAndSend(destination, payload); }
}
