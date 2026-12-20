# Mail & Kanäle – Real IServ Findings (Read-Only)

Date: 2026-12-20
Target: Authenticated WebView session on `A142` (`https://amgsnet.de`, wireless ADB + CDP on port 9222).
Safety: Strictly read-only. No mail or chat message was sent, modified, flagged, marked read, or had read receipts emitted. No personal data, message content, sender names, room names, IDs, tokens, or cookies are recorded here.

## 1. `/iserv/mail`

- `GET /iserv/mail/` redirects (HTTP 200 after redirect) to `/iserv/mail` (`text/html;charset=UTF-8`, 42,021 bytes).
- It is **not** Roundcube (`hasRcmail: false`). It is a modern IServ Vue SPA mounted on `#app-mount` with an inline JSON bootstrap element `<script id="php-data" type="application/json">`.
- Observed top-level keys of `#php-data`: `["accounts", "serverConfig", "userData"]`.
- Static JS bundle paths observed:
  - `/iserv/mail/static/assets/mailbox-BnJIMWzo.js`
  - `/iserv/mail/static/assets/mail-DT6BTAfB.js`
  - `/iserv/mail/static/assets/IndexView-Cx4ZegOh.js`
  - `/iserv/mail/static/assets/ComposeView-DBYXS9OR.js`
  - `/iserv/mail/static/assets/MessageMetadata-BgFA80it.js`
- **Status / Limit:** A142's wireless ADB disconnected before the CDP `Network.requestWillBeSent` capture on `/iserv/mail` completed. Therefore the exact internal REST/API endpoints used by the Vue SPA are **not yet observed**. No Mail API endpoints were invented or guessed. Real Mail stays honestly on `WEBVIEW_FALLBACK` until those endpoints are captured on a live session.

## 2. `/iserv/messenger` (Matrix-based)

- `GET /iserv/messenger/` returns HTTP 200 (`text/html;charset=UTF-8`, 41,667 bytes).
- Uses `matrix-js-sdk` (`/iserv/messenger/static/assets/matrix-js-sdk-BwGX121b.js`).
- **Confirmed auth endpoint (read-only session cookie reuse):**
  - `POST /iserv/messenger/authenticate` with `credentials: 'same-origin'` and `X-Requested-With: XMLHttpRequest`
  - Returns **HTTP 200 `application/json`** with keys:
    `["access_token", "device_id", "home_server", "user_id", "iserv_token", "iserv_cryptkey"]`
  - The token is kept **in memory only** — never logged, never persisted to disk/prefs.
- **Confirmed read-only Matrix Client-Server API endpoints (all HTTP 200 with `Authorization: Bearer <token>`):**
  - `GET /_matrix/client/v3/joined_rooms` → returned **27 joined rooms**.
  - `GET /_matrix/client/v3/rooms/<roomId>/state/m.room.encryption` → returns 200 if E2EE is enabled (0 of the first 8 checked rooms were encrypted; code handles encrypted rooms as locked placeholders on every room).
  - `GET /_matrix/client/v3/rooms/<roomId>/state` → observed event types: `m.room.create`, `m.room.member`, `iserv.retention`, `m.room.guest_access`, `m.room.history_visibility`, `m.room.join_rules`, `m.room.name`, `m.room.power_levels`.
  - `GET /_matrix/client/v3/rooms/<roomId>/joined_members` → HTTP 200.
  - `GET /_matrix/client/v3/rooms/<roomId>/messages?dir=b&limit=40` → HTTP 200.
  - `GET /_matrix/client/v3/sync?timeout=0&filter=...` → HTTP 200 (presence disabled, `timeline.limit=1`, state limited to `m.room.name`, `m.room.topic`, `m.room.encryption`, `m.room.canonical_alias`). No read receipts (`POST .../read_markers` or `.../receipt`) are ever called.
- **Side-effect guarantee:** Pure `GET` calls after the token exchange. No read receipts, no typing indicators, no presence updates, no sends, no reactions, no pins, no mutes.
- **E2EE handling:** Rooms with `m.room.encryption` or events of type `m.room.encrypted` are shown as a locked placeholder (`"Verschlüsselt – in IServ öffnen"`). They are never faked or decrypted.
