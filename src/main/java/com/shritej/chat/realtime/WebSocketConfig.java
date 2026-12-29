package com.shritej.chat.realtime;

import com.shritej.chat.ChatProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

/**
 * STOMP over plain WebSocket at /ws. Client → server: /app/rooms/{id}/send, /app/rooms/{id}/typing.
 * Server → client: /topic/rooms/{id} (messages), /topic/rooms/{id}/typing, /topic/rooms/{id}/presence, /user/queue/errors.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    private final StompAuthInterceptor auth;
    private final ChatProperties props;

    public WebSocketConfig(StompAuthInterceptor auth, ChatProperties props) {
        this.auth = auth;
        this.props = props;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns(props.allowedOrigins().split("\\s*,\\s*"));
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue").setHeartbeatValue(new long[]{10000, 10000})
                .setTaskScheduler(new org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler() {{ initialize(); }});
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) { registration.interceptors(auth); }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration r) { r.setMessageSizeLimit(16 * 1024); }
}
