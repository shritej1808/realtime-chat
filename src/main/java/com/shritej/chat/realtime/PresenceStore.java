package com.shritej.chat.realtime;

import java.util.Set;

/** Who is in which room, at WebSocket-session granularity (one user can have several tabs open). */
public interface PresenceStore {
    void join(long roomId, String sessionId, String username);
    void leave(long roomId, String sessionId);
    /** Distinct usernames currently in the room, across all instances for shared stores. */
    Set<String> online(long roomId);
}
