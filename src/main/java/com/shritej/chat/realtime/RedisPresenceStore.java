package com.shritej.chat.realtime;

import java.util.Set;
import java.util.TreeSet;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Presence shared by all instances: Redis hash presence:{roomId} with field = sessionId, value = username.
 * Known gap: if an instance crashes, its sessions are not removed (see AGENTS.md roadmap: per-instance heartbeat key with TTL).
 */
@Component
@ConditionalOnProperty(name = "chat.bus", havingValue = "redis")
public class RedisPresenceStore implements PresenceStore {
    private final StringRedisTemplate redis;

    public RedisPresenceStore(StringRedisTemplate redis) { this.redis = redis; }

    private static String key(long roomId) { return "presence:" + roomId; }

    public void join(long roomId, String sessionId, String username) { redis.opsForHash().put(key(roomId), sessionId, username); }

    public void leave(long roomId, String sessionId) { redis.opsForHash().delete(key(roomId), sessionId); }

    public Set<String> online(long roomId) {
        Set<String> out = new TreeSet<>();
        redis.opsForHash().values(key(roomId)).forEach(v -> out.add(v.toString()));
        return out;
    }
}
