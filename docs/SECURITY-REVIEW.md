# Security and abuse review (5 Dec 2026)

Reviewed: server (auth, admin, reports, realtime, notices), Android manifest and storage, admin UI contract. Not reviewed by anyone outside this project. No penetration test, no device test.

## Fixed in this pass
| Issue | Fix |
|---|---|
| No rate limits on HTTP | Per-IP limiter (300/min default, 30/min on /v1/auth, 10/min on admin login). RATE_LIMIT_PER_MIN, TRUST_PROXY in config. |
| WebSocket flood / socket farming | Max 40 messages/s per socket (then disconnect), max 8 sockets per IP. |
| Admin login timing revealed which emails exist | A dummy password check runs for unknown emails. |
| Profile photo URL could be any https host (peer IP leak to an attacker host) | Server accepts only *.googleusercontent.com. The Android app already ignored other hosts. |
| Android backup copied sign-in tokens to Google cloud | allowBackup=false. |
| Cleartext traffic allowed in release | Only debug and pilot builds allow it. Release refuses. |
| Missing security headers, 1 MB body limit | nosniff, no-store, no-referrer, CSP none. Body limit 64 KB. |
| Authorization header could be logged | Redacted in server logs. |
| DB pool errors could crash the process, no graceful stop | Pool error handler, SIGTERM closes sockets and the pool. |

## Already in place
Rotating refresh tokens with reuse detection, only token hashes stored. Admin: scrypt, TOTP (encrypted at rest), lockout after 5 fails, audit log, role x endpoint permission matrix tested. Report rate limit, one report per session per reporter, reporter identity hidden from roles without users.read. Suspended users cut off from live sockets at once. Strict zod schemas on every body. Generic lock-screen push text.

## Residual risks (decide before any public use)
1. Brigading: 3 sockpuppet accounts that each had one session with a target can auto-suspend them for 24h (REPORT_RULES). Mitigation ideas: ignore reporters under N days old, weigh by reporter history. Admin review lifts it.
2. Ban evasion: a new Google account gets a fresh start. Deleting now keeps the account for a 14-day grace period (reports stay attached, a re-login restores it), but after the purge the identity is gone. Fix option: keep a salted hash of the subject. Needs a privacy decision.
3. Access tokens live 15 min and are not revocable early (suspension is checked on each request, so this is covered; deletion too).
4. Refresh and appeal tokens live in plain app-private SharedPreferences. Fine on a non-rooted phone. EncryptedSharedPreferences is a free upgrade, not done.
5. TOTP codes are not replay-blocked inside their 30 s window.
6. Rate limit and matching queue are in memory: one server instance only. A restart drops the queue (clients reconnect).
7. Video is peer to peer (DTLS-SRTP). The server never sees media, so it cannot moderate live video. Moderation is report-based only.
8. Admin UI is a static site; it must be served over HTTPS and, if on another origin, CORS is not enabled on the API (by design). Serve it from the same host or add a strict allow-list.
9. Legal docs are our own drafts, never lawyer-reviewed.

## Decisions by Ahmad (5 Dec 2026, 22:58)
- Auto-suspend stays at 3 distinct reporters in 24h (REPORT_RULES).
- Deleted accounts get a grace period to come back. Length not clearly stated; 14 days chosen (DELETION_GRACE_DAYS in src/accountDeletion.ts). Purge runs at start-up and hourly.
