package com.shritej.chat.realtime;

import com.shritej.chat.auth.JwtService;
import java.util.List;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Authenticates the STOMP CONNECT frame ("Authorization: Bearer <jwt>" native header) and pins the user to the session.
 * Every later SEND/SUBSCRIBE must come from an authenticated session; subscriptions are limited to /topic/rooms/** and /user/**.
 */
@Component
public class StompAuthInterceptor implements ChannelInterceptor {
    private final JwtService jwt;

    public StompAuthInterceptor(JwtService jwt) { this.jwt = jwt; }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor acc = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (acc == null || acc.getCommand() == null) return message;
        if (acc.getCommand() == StompCommand.CONNECT) {
            String h = acc.getFirstNativeHeader("Authorization");
            if (h == null || !h.startsWith("Bearer ")) throw new MessagingException("Missing bearer token");
            try {
                String user = jwt.verify(h.substring(7));
                acc.setUser(new UsernamePasswordAuthenticationToken(user, null, List.of()));
            } catch (Exception e) {
                throw new MessagingException("Invalid token");
            }
        } else if (acc.getCommand() == StompCommand.SEND || acc.getCommand() == StompCommand.SUBSCRIBE) {
            if (acc.getUser() == null) throw new MessagingException("Not authenticated");
            String d = acc.getDestination();
            if (acc.getCommand() == StompCommand.SUBSCRIBE && (d == null || !(d.startsWith("/topic/rooms/") || d.startsWith("/user/"))))
                throw new MessagingException("Forbidden destination");
        }
        return message;
    }
}
