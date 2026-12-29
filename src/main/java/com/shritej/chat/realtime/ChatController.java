package com.shritej.chat.realtime;

import com.shritej.chat.ChatProperties;
import com.shritej.chat.message.ChatMessage;
import com.shritej.chat.message.ChatMessageRepository;
import com.shritej.chat.room.RoomRepository;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

/** STOMP handlers. Messages are validated, rate-limited per user (sliding window), persisted, then fanned out through the bus. */
@Controller
public class ChatController {
    public record SendRequest(String text) {}
    public record MessageEvent(Long id, Long roomId, String sender, String text, Instant sentAt) {
        static MessageEvent of(ChatMessage m) { return new MessageEvent(m.getId(), m.getRoomId(), m.getSender(), m.getText(), m.getSentAt()); }
    }

    private final RoomRepository rooms;
    private final ChatMessageRepository messages;
    private final ChatBus bus;
    private final ChatProperties props;
    private final Map<String, Deque<Long>> recent = new ConcurrentHashMap<>();

    public ChatController(RoomRepository rooms, ChatMessageRepository messages, ChatBus bus, ChatProperties props) {
        this.rooms = rooms;
        this.messages = messages;
        this.bus = bus;
        this.props = props;
    }

    @MessageMapping("/rooms/{roomId}/send")
    public void send(@DestinationVariable Long roomId, @Payload SendRequest req, Principal user) {
        String text = req == null || req.text() == null ? "" : req.text().strip();
        if (text.isEmpty()) throw new IllegalArgumentException("Empty message");
        if (text.length() > props.maxMessageLength()) throw new IllegalArgumentException("Message too long (max " + props.maxMessageLength() + ")");
        if (!rooms.existsById(roomId)) throw new IllegalArgumentException("Unknown room");
        if (!allow(user.getName())) throw new IllegalArgumentException("Slow down: max " + props.rateLimit().messages() + " messages per " + props.rateLimit().perSeconds() + "s");
        ChatMessage saved = messages.save(new ChatMessage(roomId, user.getName(), text, Instant.now()));
        bus.publish("/topic/rooms/" + roomId, MessageEvent.of(saved));
    }

    @MessageMapping("/rooms/{roomId}/typing")
    public void typing(@DestinationVariable Long roomId, Principal user) {
        bus.publish("/topic/rooms/" + roomId + "/typing", Map.of("roomId", roomId, "user", user.getName(), "at", Instant.now().toString()));
    }

    @MessageExceptionHandler(IllegalArgumentException.class)
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public Map<String, String> error(IllegalArgumentException e) { return Map.of("error", e.getMessage()); }

    boolean allow(String user) {
        long now = System.currentTimeMillis(), window = props.rateLimit().perSeconds() * 1000L;
        Deque<Long> q = recent.computeIfAbsent(user, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() > window) q.pollFirst();
            if (q.size() >= props.rateLimit().messages()) return false;
            q.addLast(now);
            return true;
        }
    }
}
