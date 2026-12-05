# Liqa (لقاء) — random 1:1 video chat, Android

A Bermuda-style random video chat app. Users sign in with **Google only**, confirm
they are 18+, set filters, tap start, and get matched into a live 1:1 video call.
Swipe right (or "التالي") for the next person. Built for the lowest possible
starting cost.

Status: **compiled prototype**. The app builds cleanly (v0.1.1, versionCode 2).
The server (v0.2.1) is end-to-end tested in dev mode: matchmaking, report →
auto-suspension, moderation durability across restarts, blocks, and fail-closed
auth all verified live (2026-11-24). Device status: an earlier build (v0.1.0)
was installed and opened on the owner's phone through the home screen (his own
screenshot, 2026-11-24). The current build v0.1.1 has not been installed on a
device yet, and completed Google sign-in, camera/mic capture and WebRTC calls
remain hardware-unverified. Server-side evidence (not a native-app test): real
Google ID token accepted by the production-mode server, and two browser clients
reached a WebRTC connection through it; see TEST-PLAN.md (automated tests and
the controlled LAN test that closes the device gap).

## Repository layout

- `app/` — Android app (Kotlin + Jetpack Compose, minSdk 24, target 34)
  - Google-only sign-in (`GoogleAuthManager.kt`, `play-services-auth`), wired
    to the project's real OAuth clients (see OAUTH-SETUP.md)
  - Matchmaking + signaling client (`SignalingClient.kt`, WebSocket, JSON),
    safe Arabic error mapping; refuses cleartext `ws://` to non-LAN hosts
  - 1:1 WebRTC calls (`WebRtcClient.kt`, `io.getstream:stream-webrtc-android`),
    STUN-only by default
  - Screens: onboarding (18+ gate + terms), profile setup, home (free
    gender/region filters), searching, call (remote video, local PiP, timer,
    mic, camera switch, **report**, **block**, next/swipe, end), settings
- `server/` — Node.js matchmaking + signaling server v0.2.1
  - `index.js` — WebSocket protocol, filter-aware FIFO matching, last-partner
    skip cooldown, report/block handling, Google ID-token verification
  - `db.js` — SQLite persistence layer (`node:sqlite`, zero native
    dependencies): users, reports, bans/suspensions, blocks. Rate limits and
    distinct-reporter counts are computed from the database, so moderation
    survives restarts. One-off legacy migration from the old JSON files.
  - Fail-closed auth by default; dev mode requires explicit
    `REQUIRE_VERIFIED_TOKEN=0`
  - Auto-action: 3 DISTINCT reporters within 24h → 24h suspension (never an
    automatic permanent ban; permanent bans stay a human decision);
    per-reporter rate limit 5 reports/hour, one report per room
- `design/` — high-fidelity screen renders of the app UI
- Gradle wrapper included (`./gradlew`), Gradle 8.4

## Build the app

JDK 17 + Android SDK 34:

    ./gradlew :app:assembleDebug
    # APKs (ABI splits): app/build/outputs/apk/debug/
    #   app-arm64-v8a-debug.apk  (~14.5 MB, modern phones)
    #   app-universal-debug.apk  (~29 MB, any device)

## Run the server

Node.js 22 (with `--experimental-sqlite`) or Node.js 23+ (unflagged):

    cd server
    npm install
    # production (default): verifies Google ID tokens, rejects everything else
    GOOGLE_CLIENT_ID=<web-client-id> npm start
    # local dev / LAN test only:
    REQUIRE_VERIFIED_TOKEN=0 npm start

Environment variables: `PORT` (default 8080), `HOST`, `GOOGLE_CLIENT_ID`,
`REQUIRE_VERIFIED_TOKEN`, `DB_PATH` (default `liqa.db` next to index.js).
Health check: `GET http://host:PORT/` → `{"ok":true,...}`.

Point the app at it from Settings > الخادم (`ws://<host>:8080/ws`; `wss://`
behind TLS for production). See DEPLOYMENT.md for LAN and hosting walkthroughs
and DB-SCHEMA.md for the database layout.

## Google sign-in (already configured)

Project `liqa-app-515718` in the owner's Google account (consent screen:
External / Testing). Android and Web OAuth clients are created and wired into
the app and the server audience check; the debug signing-key SHA-1 is
registered. In Testing mode with basic identity scopes (openid/email/profile)
any Google account can sign in; app verification is only required for
sensitive/restricted scopes or brand display (verified 2026-11-24:
https://support.google.com/cloud/answer/10311615 ,
https://developers.google.com/identity/protocols/oauth2/production-readiness/overview).
Details: OAUTH-SETUP.md.

## Cost plan — verified 2026-11-24 from owner sources

| Need | Current choice | Verified terms | Caveats |
| --- | --- | --- | --- |
| Signaling/matchmaking | This Node server, self-hosted | Free software | Needs a host; no host selected or approved yet — see DEPLOYMENT.md for options (Oracle Always Free, Render free tier, local PC) with their verified terms |
| Video transport | P2P WebRTC via free Google STUN | Free | Calls where neither peer is directly reachable (some symmetric/carrier-grade NATs) fail without a TURN relay; the share depends on real user networks and cannot be promised upfront |
| TURN relay | **None by default.** Plan: coturn on the same host | coturn is open source | A public free relay (Metered Open Relay, 20 GB/mo free per metered.ca/tools/openrelay) exists with shared public credentials, but call media would transit an unverified third party — deliberately not used |
| Google sign-in | Google Cloud OAuth client | Free | Done — see above |
| Distribution | Sideloaded APK | Free | Google Play: US$25 one-time developer fee — NOT spent, needs approval |

## Google Play policy feasibility — verified 2026-11-24

- **UGC policy** (support.google.com/googleplay/android-developer/answer/9876937):
  requires terms acceptance before use (done: 18+ + rules checkbox), in-app
  reporting (done), in-app **blocking of users** (done), and ongoing moderation
  (durable report log + auto-suspension; human review process still to define).
- **Child Safety Standards** (answer/14747720): explicitly applies to
  "Anonymous and Random Chat apps". Requires published CSAE standards, an
  in-app feedback mechanism (report dialog covers it), CSAM handling process,
  compliance with child safety laws, and a child safety point of contact.
  Feasible but needs: a published CSAE policy page, a CSAM reporting workflow,
  and a named safety contact before Play submission. 18+ age gate alone is not
  sufficient for Play.

## Privacy notes for testers

- Video/audio is peer-to-peer WebRTC: the other person in a call can see your
  IP address (as in Bermuda and similar apps).
- The signaling server sees connection metadata (account id, display name,
  filters, match events) and stores moderation records (reports, suspensions,
  blocks). It never sees call media; there is no TURN relay by default.

## Honest known gaps

- v0.1.1 not yet installed on a device: v0.1.0 was installed and opened
  through the home screen (owner's screenshot), but completed Google sign-in,
  camera/mic capture and WebRTC negotiation are standard-API wired and still
  unverified on hardware (no emulator available in the build environment:
  no KVM). TEST-PLAN.md has the controlled LAN test.
- Server tested in dev mode only so far; production token verification is
  fail-closed code but has not been exercised against real Google tokens.
- No TURN relay yet, no human moderation workflow beyond the raw records,
  no published CSAE/privacy pages.
- Roadmap to Bermuda parity: translation, AR filters, subscriptions — later.

## Sources (verified 2026-11-24)

- Google OAuth testing/publishing: https://support.google.com/cloud/answer/10311615
- OAuth production readiness: https://developers.google.com/identity/protocols/oauth2/production-readiness/overview
- Oracle Cloud Free Tier FAQ: https://www.oracle.com/cloud/free/faq/
- Render free tier: https://render.com/docs/free
- Metered Open Relay TURN: https://www.metered.ca/tools/openrelay/
- Google Play UGC policy: https://support.google.com/googleplay/android-developer/answer/9876937?hl=en
- Google Play Child Safety Standards: https://support.google.com/googleplay/android-developer/answer/14747720?hl=en
- Bermuda feature reference: https://camgly.com/bermuda-video-chat/ and https://play.google.com/store/apps/details?id=vixr.bermuda
