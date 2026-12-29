# Backend hosting proposal v2 - refined, for scoped approval, nothing provisioned

## Privacy assessment (replaces any earlier "media never touches a server" claim)

- Current build is STUN-only P2P: call media flows directly between the two
  phones, DTLS-SRTP encrypted. BUT each call participant's IP address is visible
  to the other participant (WebRTC candidates carry it). With strangers that
  leaks rough location. This must be disclosed before any stranger trial.
- The app contacts Google's public STUN servers (stun.l.google.com) at call
  setup: Google sees the device IP there. No media passes through STUN.
- If we add TURN later to fix restrictive NATs or hide peer IPs, encrypted
  media packets then transit our relay: the relay operator (us) sees ciphertext
  plus traffic metadata (timing, sizes, endpoints), never content. Do not
  describe any setup as "media never touches a server".
- The signaling server stores, keyed by pseudonymous Google account IDs:
  reports.log (who reported whom, when), bans.json, blocks.json. Display names
  are user-chosen. Sign-in ID tokens are sent to Google's verification endpoint
  to be checked; they are not stored.
- If hosted on a platform (e.g. Render), that platform's infrastructure can see
  connection metadata (client IPs, timing) and, where TLS terminates at their
  edge, the signaling contents themselves. A self-hosted VM avoids that.

## Options re-assessed after refinement

### Option 1: Oracle Cloud Always Free VM - durable target, unchanged
$0 within Always Free limits; card REQUIRED for identity verification with
possible temporary authorization holds (removed typically 3-5 days, no actual
charge, per https://www.oracle.com/cloud/free/faq/); no virtual/prepaid cards;
30+ day idle accounts can be suspended; ARM capacity is sometimes unavailable
("out of host capacity") - availability must be re-checked at approval time, no
retry schedule without a fresh signal. Our own VM: durable moderation files,
platform privacy, room for coturn later. Needs free DuckDNS name + Let's
Encrypt. Approval would cover account creation and Ahmad entering his own card
under these exact terms.

### Option 2: Render free web service - NOT acceptable for a strangers trial
Its free filesystem is ephemeral: bans/blocks/reports are lost on every
spin-down or redeploy (https://render.com/docs/free). For strangers, durable
moderation is a Play-policy-grade requirement, so free Render fails it. Free
Postgres exists but expires after 30 days - not a durable fix. Render also
sleeps after 15 idle minutes with ~1 min cold start, TLS terminates at their
edge, and deploys require pushing this repo to a Git provider - publishing the
source, even privately, is a separate audience decision that has not been
granted. Officially "No payment is required"
(https://render.com/docs/your-first-deploy), but 2024-2025 community reports
describe card prompts; stop if one appears. Verdict: not recommended for any
trial; at most a consenting-testers-only tech demo, and even then the
repo-publish question stands.

### Option 3: Ahmad's own PC (LAN only) - see recommendation below

## SINGLE RECOMMENDATION: controlled LAN test, $0, no accounts, no card

Server on Ahmad's Windows PC (install Node.js, run one command), two Android
phones on the same Wi-Fi, each pointed at ws://<PC-LAN-IP>:8080/ws in the app's
Settings. No router changes: same-network traffic needs no port forwarding and
the ISP/CGNAT question never arises. Nothing public, no source published, no
third party beyond Google's sign-in and STUN.

Scope and consent: testers only - Ahmad's phone plus one person he trusts with
an Android phone (or a second phone of his own if he has one). No strangers.
Before the call both testers are told: the other participant can see your IP
address in this build. Moderation durability is irrelevant at this scope; the
server still enforces auth fail-closed.

Dependencies to confirm with Ahmad, not assumed: access to a Windows PC that
can stay on during the test; two Android devices on one Wi-Fi (his plus a
trusted person's, or two of his); comfort installing Node.js (guided steps
provided on request).

If he cannot meet those, the test waits; there is no safe free public
alternative without either a card (Oracle) or unacceptable moderation loss
(Render).

Nothing provisioned, no accounts created, no card used, no repo published.

