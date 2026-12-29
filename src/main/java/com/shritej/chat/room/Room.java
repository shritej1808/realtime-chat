package com.shritej.chat.room;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "chat_room")
public class Room {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, unique = true, length = 40) private String name;
    private String createdBy;
    private Instant createdAt = Instant.now();

    protected Room() {}

    public Room(String name, String createdBy) {
        this.name = name;
        this.createdBy = createdBy;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}
