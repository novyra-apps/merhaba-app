# Liqa: profiles, posts, messages (staged plan, 28 Nov)

Requested by Ahmad (12:05): per-user database (name, age, gender, photo, interests, auto country + phone language), bottom bar (Posts / Messages / Matching in the middle), top profile button with Settings inside, coins, notifications, photo filters, matching-filters button above the bar (specific gender, local, favourite countries, excluded countries, favourite languages), profile photo uploads shown in Posts (name, photo, gender, age, country above each; add friend; chat), Messages = chat list + Friends tab, Notifications = friend request, photo like, photo comment, plus a developer-notices tab (updates, discounts).

## Stage 1 (done in source, tested on localhost only)
server/profile-store.js, server/profiles.js: profiles, interests, one avatar per user, HTTP API under /api (Google-token identity, allowlist, per-user rate limit, 18+ gate by birth year, public view hides sub/email/birth year/language, user-set country/language never overwritten by automatic values, delete-my-data). Test: server/test/profiles-test.js (33 checks, real process, restart persistence, isolation).

## Not built yet
Android profile/onboarding screens, bottom bar, Posts, Messages, Friends, Notifications, photo filters, coins UI, matching filters beyond gender/region, server-side friend/post/like/comment/chat tables, photo moderation, block/report on posts and chats.

## Storage (owner sources checked 28 Nov)
- Render free web service: filesystem is ephemeral, local SQLite lost on restart/spin-down. https://render.com/docs/free
- Render free Postgres: 1 GB, expires 30 days after creation. Same page.
- Supabase Free: 500 MB DB, 1 GB file storage, 5 GB egress, paused after 1 week of inactivity, 2 active projects. https://supabase.com/pricing
- Neon Free: scale to zero, 100 CU-hours and 5 GB transfer per month, 1 GB storage per project. https://neon.com/pricing
- Cloudflare R2 has a free tier for object storage. https://developers.cloudflare.com/r2/pricing/

## Privacy rules built in
Country/language are auto-filled once (device locale), shown to the user, correctable; user choice wins. Safety records (reports, suspensions) are kept after "delete my data", and the privacy text must say so. Photos are not scanned for abuse yet: no public Posts until a moderation path is approved.

## Update (12:20)
Stage 2 built in source: friends, posts (photo), likes, comments, notifications, developer notices, direct messages (friends only), content reports (3 distinct reporters hide a photo), blocks both ways; server tests: profiles 33, age 23, social 53, match-rules 20. Android: onboarding with exact birth date (18+ checked on phone and server, date locked after save), inferred country/language labelled as estimates, bottom bar, profile, coins (no purchases), notifications, photo filters + publish, match filters dialog, chats/friends. Tests: ApiClientTest runs the real client against the real server on localhost; ShellRenderTest uses fixture data (layout only).
Open: photo moderation, durable hosting (see storage section), second real device/human, FLAG_SECURE, video views, device test of everything.
