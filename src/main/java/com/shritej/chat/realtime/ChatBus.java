package com.shritej.chat.realtime;

/**
 * Fan-out abstraction. Every event that clients should see goes through here, never straight to the broker, so the
 * same code works for one instance (LocalChatBus) and many instances behind a load balancer (RedisChatBus).
 */
public interface ChatBus {
    void publish(String destination, Object payload);
}
