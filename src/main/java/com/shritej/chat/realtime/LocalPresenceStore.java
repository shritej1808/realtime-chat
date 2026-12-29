package com.shritej.chat.realtime;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "chat.bus", havingValue = "local", matchIfMissing = true)
public class LocalPresenceStore implements PresenceStore {
    private final Map<Long, Map<String, String>> rooms = new ConcurrentHashMap<>();

    public void join(long roomId, String sessionId, String username) {
        rooms.computeIfAbsent(roomId, k -> new ConcurrentHashMap<>()).put(sessionId, username);
    }

    public void leave(long roomId, String sessionId) {
        Map<String, String> r = rooms.get(roomId);
        if (r != null) r.remove(sessionId);
    }

    public Set<String> online(long roomId) { return new TreeSet<>(rooms.getOrDefault(roomId, Map.of()).values()); }
}
