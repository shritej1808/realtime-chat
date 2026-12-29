# Realtime Chat

**Slack-style realtime chat built on Spring Boot:** STOMP over WebSocket, JWT authentication on the CONNECT frame, rooms, live **presence**, **typing indicators**, paginated history, per-user rate limiting, and **horizontal scaling through Redis pub/sub**. Two instances behind a load balancer behave like one; CI proves it with a two-instance test.

![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3-6DB33F?logo=springboot&logoColor=white)
![WebSocket](https://img.shields.io/badge/WebSocket-STOMP-111)
![Redis](https://img.shields.io/badge/Redis-pub%2Fsub-DC382D?logo=redis&logoColor=white)
![CI](https://github.com/shritej1808/realtime-chat/actions/workflows/ci.yml/badge.svg)

> **AI assistants and new contributors:** read [`AGENTS.md`](AGENTS.md) first. It has the protocol, security model, scaling design, file map, gotchas and roadmap.

## Architecture
```
Browser ──WS /ws──► STOMP CONNECT (Authorization: Bearer JWT) ─► StompAuthInterceptor ─► user pinned to session
  SEND /app/rooms/{id}/send ─► ChatController: validate · rate-limit · persist ─► ChatBus.publish
                                                                                    │
                       local mode: broker.convertAndSend ◄──────────────────────────┤
                       redis mode: PUBLISH chat-events ─► every instance ─► its own WebSocket clients
  SUBSCRIBE /topic/rooms/{id}            ─► messages
  SUBSCRIBE /topic/rooms/{id}/presence   ─► online users (PresenceStore: in-memory or Redis hash)
  SUBSCRIBE /topic/rooms/{id}/typing     ─► "x is typing…"
  SUBSCRIBE /user/queue/errors           ─► validation / rate-limit errors for this user only
REST (JWT bearer): /api/auth/register|login · /api/rooms · /api/rooms/{id}/messages?before=&limit= · /api/rooms/{id}/presence
```

## Features
- Register and log in (BCrypt passwords, HS256 JWT with 12h expiry); the WebSocket is authenticated on CONNECT, since browsers can't send headers on the upgrade request.
- Rooms (`general`, `random` and `help` seeded), create your own.
- Live presence across tabs, devices and **instances**; typing indicator (throttled client-side).
- History with cursor pagination (`before=<id>`).
- Guard rails: 2,000-character limit, per-user sliding-window rate limit, subscription allow-list, origin allow-list, 16KB frame cap, all text escaped in the UI.
- A **zero-dependency STOMP client** (`static/stomp.js`, about 40 lines) in the bento-style UI.

## Quick start
```bash
mvn spring-boot:run                    # http://localhost:8080, open two browsers and register two users
```
Scaled out (Postgres, Redis, 2 instances on 8080 and 8081):
```bash
docker compose up --build              # log in on :8080 in one browser and :8081 in another, then chat
```

## Configuration
| Env | Default | |
|---|---|---|
| `CHAT_JWT_SECRET` | dev secret (logs a warning) | **Set in production**, at least 32 bytes |
| `CHAT_BUS` | `local` | `redis` for multi-instance |
| `REDIS_HOST` | `localhost` | With `CHAT_BUS=redis` also set `AUTOCONFIG_EXCLUDE=""` |
| `CHAT_ALLOWED_ORIGINS` | `http://localhost:*,http://127.0.0.1:*` | WebSocket origin allow-list |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` | H2 file | Postgres supported |

## Local development (IDE)
1. Install JDK 21 and Maven 3.9+. IntelliJ: open `pom.xml` and run `ChatApplication`. VS Code: use the Java and Spring Boot packs.
2. `mvn verify`: REST auth rules and a real WebSocket test (two users: presence, typing, message, history, rate limit, disconnect). The Redis two-instance test runs when `REDIS_HOST` is set: `docker run -p 6379:6379 redis:7-alpine` then `REDIS_HOST=localhost mvn verify`.

## License
MIT
