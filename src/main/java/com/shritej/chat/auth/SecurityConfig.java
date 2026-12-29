package com.shritej.chat.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * REST: stateless JWT bearer (resource server). Static UI, auth endpoints and the /ws handshake are public;
 * the WebSocket itself is authenticated on the STOMP CONNECT frame (see realtime/StompAuthInterceptor),
 * because browsers cannot set Authorization headers on the WebSocket upgrade request.
 */
@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    SecurityFilterChain chain(HttpSecurity http, JwtService jwt) throws Exception {
        http.csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                    .requestMatchers("/", "/index.html", "/app.js", "/stomp.js", "/bento.css", "/favicon.ico", "/ws/**", "/api/auth/**", "/actuator/health", "/error").permitAll()
                    .anyRequest().authenticated())
            .oauth2ResourceServer(o -> o.jwt(j -> j.decoder(jwt.decoder())));
        return http.build();
    }
}
