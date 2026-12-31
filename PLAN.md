# 0.9.3 — the batch Ahmad asked for

Working plan. One item per line group, in the order they will be done. Each item is finished only when
its check passes on the live server and, where it is visual, when a rendered image has been looked at.

## A. Call screen side rails (layout)

- Each side action is a fixed block: icon (46dp) + label row (16dp) + 2dp padding = 72dp tall, 62dp wide.
- The two rails live in the middle band (`BoxWithConstraints` + `weight(1f)`), capped at the band's
  height and scrollable inside it. No `weight` on any button, so nothing can be squeezed.
- Gap is one constant (`RailGap = 14dp`).
- **Check:** a 3-button rail needs 3x72 + 2x14 + 12 = 256dp; the band on 1080x2400 is about 669dp, so
  it fits with room to spare. Still owed: a rendered image (Robolectric `captureToImage` times out on
  this screen; needs another route before it counts as seen).

## B. Profile

- Upload a new photo from the profile screen itself (server: `POST /v1/me/photo` exists; the screen
  needs the picker wired and the photo shown).
- Cleaner, more modern profile layout. Profile screen only, nothing else in the app.

## C. Post privacy and comments

- Database: post visibility (`public` | `friends`) and comments allowed (`on` | `off`).
- Endpoint to edit an existing post (visibility + comments) and delete it.
- `/v1/posts` must respect visibility: a `friends` post is never returned to a non-friend, and is
  excluded from the profile grid for strangers.
- Client: a three-dot menu on each photo with edit / delete / privacy.
- **Check:** two accounts, one friend and one stranger, against the live server; the stranger must not
  receive the friends-only post.

## D. Posts page

- Better post design.
- Clearer filter presentation.
- Country filter as a list with flags, not a text field.

## E. Home screen

- Avatar must render from `profileImage`, including `/v1/users/:id/photo`, and fall back to the first
  letter of the name.
- No front camera anywhere outside the call screen: find every camera open and close it.

## F. Build and delivery

- `0.9.3-qa`, new file name `app-arm64-v8a-qa-0.9.3.apk`, release key, `versionName = 0.9.3-qa`.
- Boot test before sending: install/launch path exercised, not just compiled.
- Everything verified by curl against the live server first.

## Standing rules for this batch

- Do not touch WebRTC.
- Do not send anything to Ahmad; everything goes through main.
- Server deploys and migrations are the parent's call.
