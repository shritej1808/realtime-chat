# AGENTS.md: full context for AI assistants and contributors

Everything needed to continue **realtime-chat** with no prior conversation. Read it fully and keep it current.

## 1. Purpose
A portfolio-grade realtime system: WebSocket and STOMP messaging, stateless JWT security, presence, and **horizontal scaling** via Redis pub/sub, with automated proof (a two-instance test in CI).

## 2. Stack
Java 21, Spring Boot 3.3: web, websocket (simple broker), security, oauth2-resource-server (Nimbus JWT encode and decode), data-jpa (H2 or Postgres), data-redis (optional), validation, actuator. The front end is static HTML, ES modules and bento CSS, plus a hand-written STOMP client.

## 3. Protocol
| Direction | Destination | Payload |
|---|---|---|
| C→S CONNECT | header `Authorization: Bearer <jwt>` | |
| C→S SEND | `/app/rooms/{roomId}/send` | `{text}` |
| C→S SEND | `/app/rooms/{roomId}/typing` | `{}` |
| S→C | `/topic/rooms/{roomId}` | `MessageEvent{id, roomId, sender, text, sentAt}` |
| S→C | `/topic/rooms/{roomId}/presence` | `{roomId, online:[usernames]}` |
| S→C | `/topic/rooms/{roomId}/typing` | `{roomId, user, at}` |
| S→C | `/user/queue/errors` | `{error}` (only to the offending session) |
REST (Bearer JWT unless noted): `POST /api/auth/register|login` (public) → `{token, username}`; `GET /api/rooms` (with online counts); `POST /api/rooms {name}` (`[a-z0-9-]{2,40}`); `GET /api/rooms/{id}/messages?before=&limit=` (≤ 200, returned oldest→newest); `GET /api/rooms/{id}/presence`.

## 4. Security model
- Passwords: BCrypt. Usernames `[A-Za-z0-9_.-]{3,32}` (case-insensitive unique); passwords 8–128 characters.
- JWT: HS256, issuer `realtime-chat`, subject = username, TTL `chat.jwt.ttl-hours` (12). The secret is at least 32 bytes; startup fails otherwise and logs a warning if it's the dev default (`JwtService`).
- REST: `SecurityFilterChain` is stateless with CSRF disabled (bearer tokens only, no cookies). Public: static files, `/ws/**`, `/api/auth/**`, `/actuator/health` and **`/error`** (without it, validation failures forwarded to /error came back as 401; a test caught this).
- WebSocket: `StompAuthInterceptor` verifies the JWT on CONNECT and sets `acc.setUser(...)`. SEND and SUBSCRIBE need an authenticated session. SUBSCRIBE is only allowed to `/topic/rooms/**` and `/user/**`. Origins come from `chat.allowed-origins` (patterns). Frame limit 16KB.
- Message rules (`ChatController`): strip, non-empty, ≤ `max-message-length` (2000), the room must exist, rate limit `rate-limit.messages` per `per-seconds` per user (sliding window in memory, per instance). Errors are sent to `/user/queue/errors` via `@MessageExceptionHandler` + `@SendToUser(broadcast=false)`.
- XSS: the server stores raw text; the UI escapes everything (`esc()`). Keep it that way for any new client.

## 5. Scaling design
- `ChatBus` interface; **all** client-visible events go through it.
  - `LocalChatBus` (`chat.bus=local`, default) → `SimpMessagingTemplate`.
  - `RedisChatBus` (`chat.bus=redis`) publishes JSON `{destination, payload}` to channel `chat-events`; a `RedisMessageListenerContainer` on every instance forwards it to the local broker. The sender also receives its own publish, so it doesn't send locally first (no duplicates).
- `PresenceStore`: `LocalPresenceStore` (map) or `RedisPresenceStore` (hash `presence:{roomId}`, field sessionId → username).
- `PresenceTracker` keeps sessionId → (subscriptionId → roomId) **locally** (subscription ids are per session) and updates the store on SessionSubscribe, Unsubscribe and Disconnect events, then broadcasts.
- Messages are persisted before publishing, so pub/sub loss is recoverable via history.
- **Gotcha:** with Redis on the classpath, `RedisRepositoriesAutoConfiguration` is excluded by default via `spring.autoconfigure.exclude=${AUTOCONFIG_EXCLUDE:…}` and the Redis health check is off by default; redis mode must set `AUTOCONFIG_EXCLUDE=""`.

## 6. File map
| Path | Purpose |
|---|---|
| `ChatProperties.java` | `chat.*` |
| `auth/*` | UserAccount, UserRepository, JwtService, AuthController, SecurityConfig |
| `room/*` | Room entity and repository, `RoomSeed` (general, random, help) |
| `message/*` | ChatMessage entity (index roomId,id) and repository (cursor queries) |
| `realtime/WebSocketConfig.java` | `/ws`, simple broker `/topic` `/queue` with 10s heartbeats, app prefix `/app`, user prefix `/user` |
| `realtime/StompAuthInterceptor.java` | CONNECT auth and destination rules |
| `realtime/ChatBus.java`, `LocalChatBus`, `RedisChatBus` | Fan-out |
| `realtime/PresenceStore.java`, `Local…`, `Redis…`, `PresenceTracker` | Presence |
| `realtime/ChatController.java` | STOMP handlers and rate limiting |
| `web/RoomController.java` | REST rooms, history, presence |
| `static/stomp.js` | Minimal STOMP 1.2 client (CONNECT, SUBSCRIBE, UNSUBSCRIBE, SEND, MESSAGE, ERROR, client heartbeats) |
| `static/app.js`, `index.html` | UI (sessionStorage keys `chat-token` and `chat-user`) |

## 7. Tests
- `ChatIntegrationTest` (random port, profile `test`, rate limit 3 per 60s): auth rules (409 duplicate, 401 wrong password, 400 invalid input, 401 without a token); two real STOMP clients: presence shows 2, typing event, message delivered to both with the text trimmed (HTML kept raw), present in history, 4th message → "Slow down" on `/user/queue/errors`, disconnect → presence shrinks; WebSocket CONNECT rejected without or with a bad token.
- `RedisFanOutTest` (only if `REDIS_HOST` is set; CI provides it): boots **two** application contexts with `chat.bus=redis` and a shared H2 DB, sends on instance A, receives on a client connected to B, and gets a presence event.
- `StompTestClient`: test helper (`WebSocketStompClient` + Jackson converter).
- `TestRestTemplate` uses `JdkClientHttpRequestFactory` (the default factory throws HttpRetryException on 401 for streamed POSTs).
- The JS client was also verified by running `stomp.js` under Node 20 (`--experimental-websocket`) against the jar: connect, presence, send and receive.

## 8. Known limitations
1. Presence entries leak if an instance crashes (Redis hash not cleaned). The rate limiter is per instance.
2. Simple broker per instance; no guaranteed delivery or acks (history covers gaps).
3. No direct messages, edits, deletes, reactions, file uploads or read receipts yet.
4. JWT has no refresh or revocation.

## 9. Roadmap
1. **Presence hygiene:** per-instance heartbeat key with TTL; on startup or periodically, purge sessions of dead instances.
2. **DMs** (`/user/queue/dm`) and **read receipts** (last-read message id per user and room).
3. **Edits, deletes and reactions** as events plus REST.
4. **Distributed rate limit** with Redis.
5. **Refresh tokens** (HttpOnly cookie) and logout or revocation list.
6. **External broker relay** (RabbitMQ STOMP) as an alternative to Redis pub/sub; a load test with many concurrent sockets (k6 WebSocket or Gatling).
7. **Flyway**, Postgres full-text search over history.

## 10. Verify a change
```bash
mvn -B verify                                         # add REDIS_HOST=localhost with a local redis to include the fan-out test
mvn spring-boot:run                                   # two browsers → register two users → chat, check presence and typing
```

## UI theme
The UI uses the shared kit `bento.css` + `theme.js` (identical copies in all of the owner's repos; edit the master copy and re-copy). This app uses `<html data-theme="chat">`; themes: bento, ops, finance, bank, chat, ai, link. `theme.js` sets `data-mode` (light/dark) from localStorage key `ui-mode`, falling back to the OS preference, and injects the toggle into `.top`. **Never hard-code colours** in pages or JS: use variables (`--ink`, `--muted`, `--surface`, `--surface-2`, `--line`, `--accent`, `--ok`, `--warn`, `--bad`, `--c1`..`--c5`). For SVG use `style="stroke:var(--c1)"`, because CSS variables don't work in presentation attributes. All URLs in the UI are relative so the app also works behind a path prefix (e.g. `/shritej1808/<app>/`).
