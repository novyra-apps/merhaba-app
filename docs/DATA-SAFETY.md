# Data safety: diagnostics (crash and lifecycle reporting)

Scope: the on-device diagnostics added in 0.6.2 (`Diag` + `CrashGuard` → `POST /v1/crash-report`).
Reviewed 6 Dec 2026, before any rollout beyond the owner's own test devices.

## What the app uploads

Exactly four fields, plus the signed-in user id attached by the server from the auth token:

| Field | Content |
|---|---|
| `kind` | `crash` or `event` |
| `appVersion` | e.g. `0.6.4` |
| `androidSdk` | Android API level, e.g. `34` |
| `trace` | For a crash: the Java stack trace (class/method names, line numbers, exception message) plus the last ≤30 event names. For an event: one fixed event name such as `app_start`, `thread_open`, `chats_ok`, `send_fail`. |

What it never contains, by construction:

- No message content, no chat text, no post text, no comments.
- No contact identifiers: no peer ids, names, phone numbers, emails, or social handles. Event names are fixed compile-time literals; they carry no values.
- No precise location, no device identifiers (no IMEI/ANDROID_ID/ad id), no IP logging beyond the server's normal request handling.
- No profile data (the user id link exists only so we can answer "did his own crash reach us" and so account deletion can detach it).

Client side the trace is capped at 19,000 chars, server side at 20,000. The local crash file is deleted on the same launch that uploads it (`CrashGuard.take`).

## Retention and deletion

- Every insert deletes all rows older than 30 days (no cron dependency): `DELETE FROM crash_reports WHERE created_at < now() - interval '30 days'`. Covered by a test (`test/crash-report.test.ts` → "expires diagnostics older than 30 days").
- Account deletion sets `user_id` to NULL (`ON DELETE SET NULL`); the remaining anonymous rows expire within 30 days.
- Manual purge (owner, via psql): `DELETE FROM crash_reports;` or per user `DELETE FROM crash_reports WHERE user_id = '<uuid>';`.

## Who can view the data

- There is no read endpoint: the only route is `POST /v1/crash-report`. A test asserts GET variants 404.
- The rows live in the production Postgres (Neon) and are readable only through the owner's database credentials (the same access as the rest of the app's data). No admin-UI screen, no third-party analytics, no sharing.
- Authorization headers are redacted in server logs, so tokens do not leak into log storage.

## Known limits

- A stack trace's exception message could in principle include a server error string; server error strings are fixed codes (`http_500`, `invalid_request`, …), not user data.
- Events are best-effort: diagnostics never block or crash the app, and a failed upload is dropped.
