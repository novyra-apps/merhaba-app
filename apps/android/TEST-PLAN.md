# Controlled two-device test plan (nothing here is done yet)

Goal: first real runtime evidence for sign-in, matching, and a video call.

## Prerequisite 1: backend hosting (NOT done, distinct from OAuth)
OAuth is ready; the signaling server is NOT hosted anywhere. No functional call
is possible until it runs somewhere both devices can reach. Options:

A. Zero-cost LAN test (recommended first):
   - Run `node server/index.js` on any laptop/PC on the same Wi-Fi as both phones
     (Node 18+, `npm i` in server/, PORT=8080).
   - On each phone: app Settings -> Server URL -> ws://<laptop-LAN-IP>:8080/ws
     (the app has a built-in server URL field; no rebuild needed).
   - Cleartext note (verified 24 Nov): targetSdk 34 blocks cleartext by default,
     so the manifest sets usesCleartextTraffic=true AND the app refuses any
     ws:// URL whose host is not a private/loopback/link-local address
     (AppViewModel.cleartextAllowed); the default URL stays wss:// and WebRTC
     media is always DTLS-SRTP encrypted. Off-LAN unencrypted signaling cannot
     happen silently.
   - Same-LAN calls use WebRTC host candidates: no TURN, no internet dependency
     beyond Google sign-in.

B. Public hosting (needs scoped approval, none granted):
   - Oracle Cloud Always Free VM: free tier, but a card is required for identity
     verification per https://www.oracle.com/cloud/free/faq/. Card = approval.
   - Needs domain + TLS for wss:// in production; self-hosted coturn for
     restrictive NATs (STUN-only config cannot punch every NAT; no reliability
     guarantee on restrictive/symmetric NAT).
   - Public tunnels (ngrok/cloudflared) would route signaling through a third
     party; rejected for personal traffic per project constraints.

## Prerequisite 2: APK delivery (prepared, not delivered)
- Build artifacts: app-arm64-v8a-debug.apk (21.1 MB, most modern phones) and
  app-universal-debug.apk (52.8 MB, any ABI). Signed with the preserved debug
  key, so future rebuilds install as updates.
- Route options: Google Drive private share under apps.novyra to Ahmad's chosen
  Google email (no billing), or Firebase App Distribution (new console surface,
  would need approval first).

## Test steps (once both prerequisites land)
1. Install APK on two devices. Complete 18+ gate + Google sign-in on each.
   Expected: any Google account works (basic-scopes exception); a testing-mode
   warning may appear.
2. Point both apps at the LAN server URL.
3. Device A: Start. Device B: Start. Expect match, then video both directions.
4. Exercise: mute, camera flip, next/skip, report, block, end call.
5. Evidence to capture: screen recordings of sign-in + match + live video on
   both devices; server log showing verified subs and the match.

## Honest status label until then
"Compiles; sign-in configured against real Google OAuth clients; NOT yet
runtime-tested on any device. No functional-call evidence exists."

## Automated server tests (server/test/) and what they prove

Run from `server/` after `npm install` (Node 22 needs `--experimental-sqlite`; Chrome needed only for the WebRTC test). Ports are hardcoded (8095-8099); each test uses its own temp DB.

| Script | What it does | Result 2026-11-24 |
| --- | --- | --- |
| `moderation-phase1.js` (server on :8095, `REQUIRE_VERIFIED_TOKEN=0`, `DB_PATH=/tmp/x.db`) | 3 distinct reporters report one user | auto 24h suspension, live close 4003: PASS |
| `moderation-phase2-restart.js` (restart server on same DB first) | reconnect of suspended user; block persistence; control match | all PASS |
| `harness.js` + `client.html` | two headless Chrome clients with fake camera/mic use the app's signaling protocol through the server | both sides `connected` + remote track: PASS |
| `prod-token.js <id_token>` (server on :8099, production mode, `GOOGLE_CLIENT_ID` set) | garbage token rejected; real Google ID token accepted | PASS (real token minted via the Web client with the project's own Google account) |

Limits of this evidence: the WebRTC test is browser WebRTC, not the Android library; the token test covers the server's verification, not the Android sign-in UI. Neither replaces the on-device test above. Dev mode accepts any identity, so the dev-token and moderation tests say nothing about Google auth.
