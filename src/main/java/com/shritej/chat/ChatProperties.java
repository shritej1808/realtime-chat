package com.shritej.chat;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("chat")
public record ChatProperties(@DefaultValue("local") String bus, @DefaultValue Jwt jwt,
                             @DefaultValue("http://localhost:*") String allowedOrigins, @DefaultValue("2000") int maxMessageLength,
                             @DefaultValue RateLimit rateLimit) {
    public record Jwt(@DefaultValue("dev-only-secret-change-me-dev-only-secret-change-me") String secret, @DefaultValue("12") int ttlHours) {}
    public record RateLimit(@DefaultValue("10") int messages, @DefaultValue("5") int perSeconds) {}
}
