# API, phase 03 (auth, profiles, sessions)

All responses: `{ ok: true, data }` or `{ ok: false, error: { code, message } }`. Authenticated routes use `Authorization: Bearer <accessToken>` (15 min).

- POST /v1/auth/google `{ idToken, age18? }` Google-only sign-in. New accounts need `age18: true` (else 403 `age_declaration_required`). Returns accessToken, refreshToken (30 days, rotating), isNewUser.
- POST /v1/auth/refresh `{ refreshToken }` rotates. Reusing an old token revokes the whole family.
- POST /v1/auth/logout `{ refreshToken }`
- GET /v1/me, PATCH /v1/me (displayName, bio, country, language, gender, genderVisible, birthYear, profileImage https only), PUT /v1/me/preferences, DELETE /v1/me (account locked at once, data kept 14 days, signing in again restores it, then purged; returns graceDays)
- GET /v1/sessions/current, GET /v1/sessions (history), POST /v1/sessions/:id/end
- Session creation is internal (`createSession`), called by matching in phase 04. It refuses blocked pairs, inactive users and users already in a session.

Privacy: peers see only displayName, bio, country, language, profileImage, and gender only if genderVisible. Never email or birth year.
Status: tested on PGlite with a fake Google verifier. Not tested against real Postgres or a real Google token.
