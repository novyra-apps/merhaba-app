# MERHABA (مرحبا)

Random 1:1 video chat for adults (18+). Google sign-in only. Monorepo.

Current version: **Android 0.6.9** (versionCode 22).

## Layout

- `apps/android`: Android app (Kotlin + Jetpack Compose, WebRTC, minSdk 26, target 34)
- `apps/server`: TypeScript backend (Fastify, Postgres/Neon, JWT auth, WebSocket signaling)
- `apps/admin`: admin dashboard (foundation only)
- `db/migrations`: SQL schema, applied in order (`0001` … `0006`)
- `infra`: local development files

## Deployed state

- Backend: Render free web service `merhaba-server`, auto-deploys from this repo's `main` (`apps/server` root). Free tier sleeps when idle; the app retries automatically.
- Database: Neon free Postgres (EU). Migrations are run **manually** with `npm run migrate` against the Neon URL; they are not run by deploys.
- TURN: Metered free tier (only TURN; no paid relay).
- Push: Firebase Cloud Messaging when configured; the app works without it.

## Features (0.6.0)

- Animated splash during the sign-in check, then Google sign-in (one tap, Google button with logo).
- 5-step onboarding: profile info (name + Google photo, editable, no uploads), birth date via day/month/year pickers (18+ enforced client and server side), gender cards, interest cards, permissions explainer.
- Camera-first home: live front camera behind the UI, big pulsing start button, filters pill (gender / local / preferred + excluded countries / languages), profile avatar + coins (top-right), notifications / camera filters / match history (top-left).
- Bottom bar: messages (left), home (center), posts (right).
- Matching: radar search screen with your photo, rotating tips and the active filter state ("global" vs filtered).
- Call: peer video full screen, self-view small box top-right, peer identity (name, gender icon, age, country flag) on top, peer avatar chip opens their profile, swipe or "next" to skip, in-call text chat, report/block, add friend, gifts.
- Match history: every connected call is recorded (`/v1/match-history`) and listed in the app with time and duration.
- Notifications screen split into app activity vs system (warnings/sanctions).
- Friends: requests, accept/remove; friends tab inside messages.
- Moderation: auto-suspend at 3 distinct reporters in 24h, sanctions + appeal flow, 14-day account-deletion grace.

- Posts feed: real photo posts (JPEG/PNG, server-checked), likes, comments, delete, report with auto-hide after 3 distinct reporters in 24h, add-friend/message from a post. Blocked users never see each other's posts.
- Friend-to-friend messaging: real text chats between friends only, incremental sync, chat list with the last message.

## Honest gaps (not built yet)

- Camera beauty filters: placeholder page; no filter engine.
- Coins: balance display only. No purchases, no paywall, by design.
- Device verification: releases are checked with unit tests and JVM renders, not on-device QA.

## Build and test

Server:

    cd apps/server && npm ci && npm test          # runs on in-process Postgres (PGlite)
    npm run typecheck
    npm run migrate                               # needs DATABASE_URL in the environment

Android (needs JDK 17 and Android SDK 34; the wrapper fetches Gradle 8.4 on first run; point it at the SDK with `ANDROID_HOME` or a `local.properties` holding `sdk.dir`):

    cd apps/android && ./gradlew --max-workers=1 --no-daemon assembleDebug testDebugUnitTest

- Unit + JVM render tests: 118 tests, and `app/build/shots2/` holds a rendered PNG per screen.
- Debug APKs land in `app/build/outputs/apk/debug/` (arm64-v8a, x86_64, universal).
- The Gradle wrapper (`gradlew` + `gradle/wrapper/gradle-wrapper.jar`) is committed, so no local Gradle install is needed.
- Signing keys are never stored in the repo (see `apps/android/SIGNING.md`).

## Rules that shape this repo

- Free tools only: no paid hosting, no in-app purchases, no paywall.
- Privacy: no photo uploads (Google photo URL only), no screenshot/screen-record inside calls (FLAG_SECURE), notices shown in-app only.
- Legal texts (privacy, terms, community rules) are in-app drafts, not lawyer-reviewed.
