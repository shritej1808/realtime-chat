package com.shritej.chat.realtime;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.messaging.simp.SimpMessagingTemplate;

/**
 * Horizontal scaling: publish {destination, payload} to the Redis channel "chat-events"; every instance (including the
 * sender) receives it and pushes it to its own locally connected WebSocket clients. Redis pub/sub is fire-and-forget,
 * which is fine here because messages are persisted in the DB first and clients can re-fetch history.
 */
@Configuration
@ConditionalOnProperty(name = "chat.bus", havingValue = "redis")
public class RedisChatBus {
    static final String CHANNEL = "chat-events";
    private static final Logger log = LoggerFactory.getLogger(RedisChatBus.class);

    @Bean
    ChatBus redisBus(StringRedisTemplate redis, ObjectMapper json) {
        return (destination, payload) -> {
            try {
                redis.convertAndSend(CHANNEL, json.writeValueAsString(Map.of("destination", destination, "payload", payload)));
            } catch (Exception e) {
                log.error("Redis publish failed: {}", e.getMessage());
            }
        };
    }

    @Bean
    RedisMessageListenerContainer chatEventsListener(RedisConnectionFactory cf, SimpMessagingTemplate broker, ObjectMapper json) {
        RedisMessageListenerContainer c = new RedisMessageListenerContainer();
        c.setConnectionFactory(cf);
        c.addMessageListener((message, pattern) -> {
            try {
                JsonNode n = json.readTree(message.getBody());
                broker.convertAndSend(n.get("destination").asText(), json.treeToValue(n.get("payload"), Object.class));
            } catch (Exception e) {
                log.error("Bad chat event: {}", e.getMessage());
            }
        }, new ChannelTopic(CHANNEL));
        return c;
    }
}
