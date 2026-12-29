# Deploying the Liqa server

The server is a single Node.js process with an embedded SQLite database. No
external services, no native modules, no build step. Any machine that can run
Node.js 22+ can host it.

## 1. Local run (any OS, including Windows)

1. Install Node.js 22 LTS or newer from https://nodejs.org/ (the installer
   needs no compiler or extra tools).
2. Open a terminal in the `server/` folder:

       npm install
       REQUIRE_VERIFIED_TOKEN=0 npm start        # Windows CMD:
                                                 #   set REQUIRE_VERIFIED_TOKEN=0 && npm start
                                                 # PowerShell:
                                                 #   $env:REQUIRE_VERIFIED_TOKEN="0"; npm start

3. Health check: open http://localhost:8080/ → `{"ok":true,...}`.
4. The database file `liqa.db` is created next to `index.js` on first run.
   Backups = copy that one file while the server is stopped.

Notes:
- Node 22 prints an experimental-SQLite warning on startup; harmless. Node 23+
  runs it unflagged (`npm run start:node23`).
- Dev mode (`REQUIRE_VERIFIED_TOKEN=0`) accepts any sign-in and an optional
  `devSub` field for stable test identities. Never run dev mode on a public
  address: anyone could claim any identity. Production (default, no env var)
  verifies Google ID tokens and fails closed.

## 2. Controlled LAN test (two phones on one Wi-Fi)

1. Run the server on a PC as above (dev mode is fine on a private LAN).
2. Find the PC's LAN IP (`ipconfig` on Windows, e.g. 192.168.1.20).
3. In the app on each phone: Settings > الخادم → `ws://192.168.1.20:8080/ws`.
   Cleartext `ws://` is accepted only for LAN/private addresses; anything else
   must use `wss://`.
4. If the phones cannot connect, allow inbound TCP 8080 in the PC firewall.
5. Full scenario checklist: TEST-PLAN.md.

## 3. Hosting options (none selected or approved yet)

Verified 2026-11-24 from owner sources:

- **Oracle Cloud Always Free VM** — "Always Free services available for an
  unlimited period of time" (https://www.oracle.com/cloud/free/faq/). Sign-up
  requires a credit or debit card for identity verification (temporary
  authorization hold, released without charge); no virtual/prepaid cards; one
  free account per person; VMs idle 30+ days may be suspended; ARM capacity
  can be unavailable at signup. Account must be created by the owner.
- **Render free web service** — no payment required
  (https://render.com/docs/your-first-deploy); free instances sleep after
  15 min of inactivity (cold start on next connect), 750 instance-hours/month,
  and the filesystem is ephemeral — the SQLite file would be lost on
  redeploy/restart unless a paid disk is attached
  (https://render.com/docs/free). Workable for a demo, lossy for moderation
  data without a disk.
- **The owner's own PC / any always-on machine** — free, full control, data
  stays local; needs the machine to stay on and a stable IP or tunnel for
  phones outside the LAN.

For any public deployment: put the server behind TLS (Caddy or nginx +
Let's Encrypt) and connect with `wss://`; the app refuses cleartext to
non-LAN hosts. Set `GOOGLE_CLIENT_ID` to the Web client ID so token
verification enforces the right audience.

## 4. Production checklist

- [ ] `GOOGLE_CLIENT_ID` set (Web client ID from OAUTH-SETUP.md)
- [ ] `REQUIRE_VERIFIED_TOKEN` unset (default = enforced)
- [ ] TLS in front, app points to `wss://...`
- [ ] `DB_PATH` on persistent storage, backup routine for `liqa.db`
- [ ] Human review process for the `reports` table (see DB-SCHEMA.md)
- [ ] TURN relay (coturn) if real users hit unreachable-NAT call failures

## 4. Pilot environment variables (production mode)
- ALLOWED_EMAILS=comma,separated,emails   (required; empty = reject everyone)
- GOOGLE_CLIENT_ID=<Web client id>        (public id, not a secret)
- Never set REQUIRE_VERIFIED_TOKEN=0 or OPEN_REGISTRATION=1 on a public address.
- See PILOT.md for data stored, limits and stop conditions.

## 5. Current pilot deployment (28 Nov 2026)
- Host: Render free web service `liqa-server`, https://liqa-server.onrender.com (ws path /ws), account apps.novyra@gmail.com via GitHub login.
- Source: private GitHub repo novyra-apps/liqa-server (server code only, no secrets). Render GitHub app limited to that repo.
- Env: ALLOWED_EMAILS=apps.novyra@gmail.com, GOOGLE_CLIENT_ID=<public web client id>, NODE_VERSION=22.13.0. Not set: OPEN_REGISTRATION, REQUIRE_VERIFIED_TOKEN.
- Verified from outside: no token / devSub / fake token => auth_required; /peer not served. NOT verified: real owner token accepted, a second real account rejected, phone sign-in, any call.
- Limits: free tier sleeps after 15 min idle (~1 min wake) and wipes SQLite on restart/redeploy (bans and blocks reset). Allowlist only, no open matching.
- App 0.1.3 default server = wss://liqa-server.onrender.com/ws.

## 7. Connection flow (v8)
ConnectionFlow.kt: connect timeout 25 s, up to 4 automatic attempts while the free host wakes (about a minute), a "server is waking" state after 8 s, distinct final messages for auth_required, not_allowed, suspended and banned (no retry), a retry button for transport failures, and no stale "connecting" label when the socket closes. Covered by ConnectionFlowTest (10 JVM tests) and ConnectionUiRenderTest (Robolectric renders of 4 states). Not phone-tested.

## Durable storage mirror (Supabase Postgres, free private pilot)

Server env (all five set together; leave unset for local-only storage):
  PGHOST=aws-0-eu-west-1.pooler.supabase.com   PGPORT=5432
  PGUSER=postgres.<project-ref>                PGDATABASE=postgres
  PGPASSWORD=<database password, set only as a host secret, never in the repo>
The session pooler is used because Render is IPv4-only (direct connections are IPv6; the dedicated IPv4 add-on is paid and NOT used).
With these set the server loads all profile/social/ban/block/report tables from Postgres at start and copies every change back
(about 1 s later, and on SIGTERM). If Postgres is unreachable at start the server refuses to run rather than silently losing data.
Not mirrored on purpose: `users` (Google email). Single instance only. TLS is on but the pooler certificate is not verified.
A hard crash can lose the last ~1 s of changes. Free Supabase projects pause after 1 week of inactivity (restorable by the owner).
Tests: test/mirror-test.js (PGlite = real Postgres engine, 4 process restarts, delete-my-data, isolation). The real Supabase project
has NOT been exercised yet.
Report policy env (all optional): POST_AUTOHIDE_REPORTERS (default 0 = never auto-hide), REPORT_MIN_ACCOUNT_AGE_HOURS (24), REPORTS_PER_DAY (10).

## Fail-closed startup and rollback (v0.3.1)
- With token checks enforced (production), the server **refuses to start** unless `DATABASE_URL`/`PGHOST` is set and the boot self-check
  (write, read, delete on `_liqa_selfcheck`) passes. A deliberate local-only run needs `LIQA_LOCAL_ONLY=1` (or dev mode `REQUIRE_VERIFIED_TOKEN=0`),
  and both are refused when `RENDER` is set. Nothing silently serves an empty local database.
- **Do not roll back to an older commit.** Code older than 0.3.0 ignores Postgres and would serve an empty local database while the real data
  sits untouched in Supabase. Recovery: fix forward, or in Render use Suspend (service stops, Postgres untouched). Never delete the Supabase project or
  its env vars as part of a rollback. To keep a pre-0.3 build reachable, tag it (`pre-supabase`) but do not redeploy it with real data present.
- **Single instance only.** Each instance keeps a local SQLite working copy and mirrors to Postgres; two instances would overwrite each other. Keep Render at 1 instance.
- Preflight, in order: (1) Render env set (DATABASE_URL via the Supabase session pooler, user postgres.<ref>, TLS verified with certs/supabase-root-2021-ca.crt, which is byte-identical to the dashboard download https://supabase-downloads.s3-ap-southeast-1.amazonaws.com/prod/ssl/prod-ca-2021.crt); (2) deploy; (3) `GET /api/storage-status` must show durable:true and selfCheck "ok ..." (the self-check is the real-credential write/read/delete); if the boot fails the old service is unaffected until the new deploy is live and health-checked; (4) phone restart test.

## Retries, duplicates and safety writes
- A write answered 503 `storage_unavailable` may still be saved later by the background retry. Send an `Idempotency-Key` header on POST to make a retry safe: the server remembers the first answer for 15 minutes (in memory, one instance) and replays it instead of writing again. Tested: 503, then two retries with one key, exactly one row.
- The app source (v13) sends a stable Idempotency-Key per action (reused when the same action is retried after a 503 or network failure, dropped after success), covering posts, comments, messages and post reports; JVM-tested with a fake HTTP layer (IdempotencyKeyTest), not yet on a phone. The installed v11 app does not send it.
- WebSocket block/report/auto-suspend: the server now waits until the change is in Postgres, then sends `block_ack`/`report_ack`; if Postgres cannot take it, it sends `storage_error` and keeps retrying in the background. Old apps ignore unknown message types (replayed in old-client-compat test). A crash inside that window can still lose that one block/report, and old apps cannot tell.
