# Google OAuth setup - DONE (24 Nov 2026)

Project: liqa-app-515718 ("liqa-app") on Google Cloud, account apps.novyra@gmail.com.
Consent screen: External, Testing mode, app name "Liqa لقاء". Support/dev email: apps.novyra@gmail.com.

OAuth clients:
- Android: 847844507071-kcu4j6llueeecvtklkkimm5tf74t90vf.apps.googleusercontent.com
  (package com.liqa.app, debug keystore SHA-1 B5:30:14:FB:68:D0:9A:3C:C5:FC:BD:EB:67:45:FD:21:90:77:27:47)
- Web: 847844507071-tg72fad7clae88l8g50bg38kgepiuk64.apps.googleusercontent.com
  (used by the app to request ID tokens; server verifies aud against it via GOOGLE_CLIENT_ID)

Test users: apps.novyra@gmail.com.

Who can sign in while in Testing mode (source-grounded, 24 Nov 2026):
- The app requests ONLY basic identity scopes (openid, email, profile) via Google
  Sign-In. Per Google, apps in Testing that request only these scopes (or use
  Sign in with Google) do NOT require users to be on the test-user allowlist:
  any Google account can sign in. Users may see a warning that the app is in
  testing. Sources:
  - https://support.google.com/cloud/answer/10311615 (Setting up your OAuth
    consent screen: Testing caps the allowlist at up to 100 test users, quota
    consumed once added; exception for openid/email/profile and Sign in with
    Google requests)
  - https://developers.google.com/identity/protocols/oauth2/production-readiness/overview
    (Testing + External: allowlist hard cap 100, exception for basic identity
    scopes; Published + Unverified: 100 total user cap applies only when
    requesting sensitive/restricted scopes)
- Verification becomes mandatory only if we later request sensitive/restricted
  scopes or want the app name/logo shown on the consent screen in production.

Limits and follow-ups:
- The debug SHA-1 above belongs to THIS build machine's debug keystore (backed up
  outside the repo). A release build signed with a real keystore needs its own
  Android client entry with that keystore's SHA-1 (Play App Signing changes it
  again - use the Play Console value).
- $300 GCP free trial NOT started; no billing account linked. OAuth/consent
  features used here are free without billing.
