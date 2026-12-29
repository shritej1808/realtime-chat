package com.shritej.chat.auth;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "chat_user")
public class UserAccount {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, unique = true, length = 32) private String username;
    @Column(nullable = false) private String passwordHash;   // BCrypt
    private Instant createdAt = Instant.now();

    protected UserAccount() {}

    public UserAccount(String username, String passwordHash) {
        this.username = username;
        this.passwordHash = passwordHash;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
}
