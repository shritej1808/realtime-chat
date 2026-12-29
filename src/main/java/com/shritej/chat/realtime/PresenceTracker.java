package com.shritej.chat.realtime;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;
import org.springframework.web.socket.messaging.SessionUnsubscribeEvent;

/**
 * Presence = "subscribed to /topic/rooms/{id}". Subscribe joins, unsubscribe/disconnect leaves, and every change
 * broadcasts the room's online list on /topic/rooms/{id}/presence. Subscription ids are per session and per instance,
 * so the subscriptionId → room map stays local even when the presence store is shared.
 */
@Component
public class PresenceTracker {
    private static final Pattern ROOM = Pattern.compile("^/topic/rooms/(\\d+)$");
    private final PresenceStore store;
    private final ChatBus bus;
    private final Map<String, Map<String, Long>> subs = new ConcurrentHashMap<>();   // sessionId → (subscriptionId → roomId)

    public PresenceTracker(PresenceStore store, ChatBus bus) {
        this.store = store;
        this.bus = bus;
    }

    @EventListener
    public void onSubscribe(SessionSubscribeEvent e) {
        StompHeaderAccessor a = StompHeaderAccessor.wrap(e.getMessage());
        Matcher m = ROOM.matcher(a.getDestination() == null ? "" : a.getDestination());
        if (!m.matches() || a.getUser() == null) return;
        long room = Long.parseLong(m.group(1));
        subs.computeIfAbsent(a.getSessionId(), k -> new ConcurrentHashMap<>()).put(a.getSubscriptionId(), room);
        store.join(room, a.getSessionId(), a.getUser().getName());
        broadcast(room);
    }

    @EventListener
    public void onUnsubscribe(SessionUnsubscribeEvent e) {
        StompHeaderAccessor a = StompHeaderAccessor.wrap(e.getMessage());
        Map<String, Long> s = subs.get(a.getSessionId());
        Long room = s == null ? null : s.remove(a.getSubscriptionId());
        if (room != null) {
            store.leave(room, a.getSessionId());
            broadcast(room);
        }
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent e) {
        Map<String, Long> s = subs.remove(e.getSessionId());
        if (s == null) return;
        for (Long room : Set.copyOf(s.values())) {
            store.leave(room, e.getSessionId());
            broadcast(room);
        }
    }

    public void broadcast(long room) { bus.publish("/topic/rooms/" + room + "/presence", Map.of("roomId", room, "online", store.online(room))); }
}
