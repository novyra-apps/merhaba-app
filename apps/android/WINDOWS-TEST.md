# Windows PC + one Android phone: first call test (free, LAN only)

Goal: the phone app (v0.1.1) calls a browser on the PC, through a Liqa server on the PC.
This tests: app install, camera/mic permission, app-to-server signaling, and an Android WebRTC call.
It does NOT test: real Google sign-in against a verified server, the internet, two phones, strangers.

Needs: PC and phone on the same home Wi-Fi, Node.js LTS (https://nodejs.org/en/download; v22.13+ or newer, current LTS v26.13.1 checked against this server on Linux, not yet on Windows), Chrome on the PC.

1. Unzip the source package on the PC. Open PowerShell in the `server` folder.
2. `npm install` (installs one small library, `ws`).
3. Start (dev mode, LAN only, never on a public address):
       $env:REQUIRE_VERIFIED_TOKEN="0"; node index.js
   (if Node says node:sqlite is unavailable, use: node --experimental-sqlite index.js)
   Expect: "liqa-server listening on :8080 ... token verification OFF (dev mode)".
4. `ipconfig` -> note the IPv4 address of the Wi-Fi adapter (e.g. 192.168.1.20).
5. Windows Firewall prompt for Node.js: tick ONLY "Private networks", never Public. After the test remove the rule (Windows Security > Firewall > Allow an app) or delete the folder's server process.
6. On the PC open Chrome at http://localhost:8080/peer , press Start, allow camera/mic.
7. On the phone: install the APK, open the app, Settings > server =
       ws://192.168.1.20:8080/ws      (use your IP)
   then sign in and start a search.
8. Expected: the PC page shows "matched", "connection: connected", and each side sees the other's video.
9. Note what happened, with screenshots from both sides. Stop the server with Ctrl+C.

## Exposure and limits (read before running)
- Dev mode has NO authentication: while the server runs, any device on that Wi-Fi that can reach PC:8080
  can connect, take any name, and open /peer. Use your own home network, not a shared/public one, and stop it after the test.
  The server listens on all network interfaces of the PC (not only the Wi-Fi one).
- Signaling is plain ws:// (unencrypted) on the LAN. The call media itself is DTLS-SRTP encrypted.
- The phone app is configured with Google STUN servers, so it may contact stun.l.google.com during the call.
  Whether the media goes directly phone-to-PC on the LAN or somewhere else is NOT verified on a real phone yet.
- The production default is unchanged: without REQUIRE_VERIFIED_TOKEN=0 the server verifies Google ID tokens and fails closed.
