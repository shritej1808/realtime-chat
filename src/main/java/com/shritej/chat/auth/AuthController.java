package com.shritej.chat.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    public record Credentials(@Pattern(regexp = "[A-Za-z0-9_.-]{3,32}", message = "3-32 letters, digits, . _ -") String username,
                              @Size(min = 8, max = 128, message = "at least 8 characters") String password) {}

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthController(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody Credentials c) {
        if (users.existsByUsernameIgnoreCase(c.username())) return ResponseEntity.status(409).body(Map.of("error", "Username taken"));
        users.save(new UserAccount(c.username(), encoder.encode(c.password())));
        return ResponseEntity.status(201).body(Map.of("token", jwt.issue(c.username()), "username", c.username()));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Credentials c) {
        return users.findByUsernameIgnoreCase(c.username() == null ? "" : c.username())
                .filter(u -> c.password() != null && encoder.matches(c.password(), u.getPasswordHash()))
                .<ResponseEntity<?>>map(u -> ResponseEntity.ok(Map.of("token", jwt.issue(u.getUsername()), "username", u.getUsername())))
                .orElse(ResponseEntity.status(401).body(Map.of("error", "Invalid username or password")));
    }
}
