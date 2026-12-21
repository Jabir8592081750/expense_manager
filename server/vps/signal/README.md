# WebRTC backend for screen mirroring (item 8)

Runs on the VPS, isolated from the existing site.

- **coturn** (TURN/STUN) — ports 3478 (STUN/TURN) and 5349 (TLS), relay 49160–49200/udp.
  Config in `/etc/turnserver.conf`; TLS via a copy of the Let's Encrypt cert in
  `/etc/coturn/certs/` (refreshed by a certbot deploy hook). Internal IP ranges are
  denied so the relay can't reach WireGuard/localhost. `static-auth-secret` lives in
  `/etc/moneytrack/config.php` (`turn_secret`).
- **server.js** — Node WebSocket signaling at `wss://srv2263680.hstgr.cloud/signal`.
  Authenticates the account token against `mt_tokens`, rooms by account, relays
  offer/answer/ICE between the account's devices. systemd unit `moneytrack-signal`,
  listens on 127.0.0.1:8081, proxied by nginx. DB creds in `/etc/moneytrack/signal.env`.
- The app gets ICE servers (STUN + ephemeral TURN creds) from the API `ice` action.

Verified: wss relay works between two authenticated clients; bad tokens are closed (4001).
