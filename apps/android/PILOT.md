# Liqa private pilot: scope, data, limits (prepared 2026-11-28, NOT deployed)

Nothing here is deployed or approved. This is the proposal's technical basis.

## What the server enforces
- Production mode (default) verifies Google ID tokens, audience = the Web client.
- NEW: allowlist. Only a verified Google account whose email is in ALLOWED_EMAILS
  and which Google reports as email_verified is accepted. A non-listed account is
  rejected with `not_allowed` (close code 4004) BEFORE anything about it is stored.
  If ALLOWED_EMAILS is empty, everyone is rejected. OPEN_REGISTRATION=1 is the only
  way to open it and must not be set for a pilot.
  This is separate from Google OAuth "Testing" mode and does not rely on it.
- NEW: keepalive. Server pings every 25 s and drops sockets that do not answer.
  Tested locally: a ponging client survives two rounds, a non-ponging one is cut.
- Dev mode (REQUIRE_VERIFIED_TOKEN=0), /peer and devSub are never served in production.

## Data the server stores (SQLite, in the server's local file)
- users: Google sub, email, display name, gender, region, created/last seen.
- reports: time, room, reason, reporter and reported sub and display name.
- bans/suspensions and per-user blocks (subs).
- Not stored: video, audio, chat media, IP addresses (not logged by the app code;
  the host's own platform logs are separate).
## Data shared with the other participant
- Display name, gender, region and the pseudonymous Google sub (used for reports).
- Peer-to-peer media: each side learns the other's IP address through WebRTC.
  Google STUN servers see connection setup. No TURN relay is configured.

## Known limits
- Free hosts with ephemeral disks (e.g. Render free) wipe the SQLite file on
  restart, spin-down (15 min idle) and redeploy. Bans, suspensions and blocks are
  lost then. That is acceptable ONLY because the pilot is allowlist-only: no
  strangers can be matched, so nothing to moderate. It must not be used for open
  matching.
- Cold start after spin-down takes about a minute.
- Cross-network call success is untested without TURN.
- All tests are JVM/localhost. No phone test has been done.

## Stop conditions
Stop and delete the service if: a non-allowlisted account gets in, the free tier
asks for a card or would bill, the service is public without the allowlist, or
the owner says stop.
