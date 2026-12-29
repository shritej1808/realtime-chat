package com.shritej.chat.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.shritej.chat.ChatProperties;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

/** HS256 JWTs (Nimbus via Spring Security). Same decoder is used for REST (resource server) and the STOMP CONNECT frame. */
@Service
public class JwtService {
    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final int ttlHours;

    public JwtService(ChatProperties props) {
        byte[] secret = props.jwt().secret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) throw new IllegalStateException("CHAT_JWT_SECRET must be at least 32 bytes");
        if (props.jwt().secret().startsWith("dev-only")) log.warn("Using the built-in development JWT secret. Set CHAT_JWT_SECRET in production.");
        SecretKey key = new SecretKeySpec(secret, "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        this.ttlHours = props.jwt().ttlHours();
    }

    public String issue(String username) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("realtime-chat").subject(username).issuedAt(now)
                .expiresAt(now.plus(ttlHours, ChronoUnit.HOURS)).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    /** @return username, or throws JwtException if invalid or expired */
    public String verify(String token) { return decoder.decode(token).getSubject(); }

    public JwtDecoder decoder() { return decoder; }
}
