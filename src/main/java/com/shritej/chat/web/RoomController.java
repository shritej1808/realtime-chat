package com.shritej.chat.web;

import com.shritej.chat.message.ChatMessageRepository;
import com.shritej.chat.realtime.ChatController.MessageEvent;
import com.shritej.chat.realtime.PresenceStore;
import com.shritej.chat.room.Room;
import com.shritej.chat.room.RoomRepository;
import java.security.Principal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {
    private final RoomRepository rooms;
    private final ChatMessageRepository messages;
    private final PresenceStore presence;

    public RoomController(RoomRepository rooms, ChatMessageRepository messages, PresenceStore presence) {
        this.rooms = rooms;
        this.messages = messages;
        this.presence = presence;
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        return rooms.findAllByOrderByNameAsc().stream()
                .map(r -> Map.<String, Object>of("id", r.getId(), "name", r.getName(), "online", presence.online(r.getId()).size())).toList();
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody Map<String, String> body, Principal user) {
        String name = body.getOrDefault("name", "").trim().toLowerCase();
        if (!name.matches("[a-z0-9-]{2,40}")) return ResponseEntity.badRequest().body(Map.of("error", "Room name: 2-40 chars, a-z 0-9 -"));
        if (rooms.existsByNameIgnoreCase(name)) return ResponseEntity.status(409).body(Map.of("error", "Room exists"));
        return ResponseEntity.status(201).body(rooms.save(new Room(name, user.getName())));
    }

    /** History, newest page first, returned oldest→newest for rendering. Use ?before={oldestId} for infinite scroll. */
    @GetMapping("/{id}/messages")
    public ResponseEntity<?> history(@PathVariable Long id, @RequestParam(required = false) Long before, @RequestParam(defaultValue = "50") int limit) {
        if (!rooms.existsById(id)) return ResponseEntity.notFound().build();
        var page = PageRequest.of(0, Math.max(1, Math.min(limit, 200)));
        List<MessageEvent> l = new ArrayList<>((before == null ? messages.findByRoomIdOrderByIdDesc(id, page)
                : messages.findByRoomIdAndIdLessThanOrderByIdDesc(id, before, page)).stream().map(m ->
                new MessageEvent(m.getId(), m.getRoomId(), m.getSender(), m.getText(), m.getSentAt())).toList());
        Collections.reverse(l);
        return ResponseEntity.ok(l);
    }

    @GetMapping("/{id}/presence")
    public Map<String, Object> presence(@PathVariable Long id) { return Map.of("roomId", id, "online", presence.online(id)); }

}
