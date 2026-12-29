package com.shritej.chat.message;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "chat_message", indexes = @Index(columnList = "roomId,id"))
public class ChatMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long roomId;
    @Column(nullable = false, length = 32) private String sender;
    @Column(nullable = false, length = 2000) private String text;
    @Column(nullable = false) private Instant sentAt;

    protected ChatMessage() {}

    public ChatMessage(Long roomId, String sender, String text, Instant sentAt) {
        this.roomId = roomId;
        this.sender = sender;
        this.text = text;
        this.sentAt = sentAt;
    }

    public Long getId() { return id; }
    public Long getRoomId() { return roomId; }
    public String getSender() { return sender; }
    public String getText() { return text; }
    public Instant getSentAt() { return sentAt; }
}
