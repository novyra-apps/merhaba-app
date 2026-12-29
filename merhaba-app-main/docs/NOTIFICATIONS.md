# Notifications (phase 09)

## What exists
- Server stores every notice (warning, sanction, appeal decision) and exposes GET /v1/me/notifications, POST /v1/me/notifications/read, PUT/DELETE /v1/me/device. Restricted users can read them.
- Push text is always generic ("You have a new notice"). Details only show inside the app.
- FCM v1 sender is built in (no extra dependency). It stays off until FCM_SERVICE_ACCOUNT_JSON is set (env only).
- Android: in-app notices screen, unread count in the home menu, one fetch on launch and on page change (no polling), mark read on open.

## Firebase status (5 Dec 2026)
Project "Merhaba" created on apps.novyra@gmail.com: ID merhaba-568d8, number 178428755630, Spark plan ($0), Gemini and Analytics off. Android app com.marhaba.app registered (no SHA-1 yet). Console: https://console.firebase.google.com/u/1/project/merhaba-568d8/settings/general
Still to do: download google-services.json (Project settings > Your apps; the browser download could not be fetched by the build box), add the FCM SDK, create a service account key for the server (a secret: save via vault, never git).

## Not done
1. Create a Firebase project (Spark plan, free) and add the Android app com.marhaba.app with the SHA-1.
2. Put google-services.json in apps/android/app/ and add the Firebase messaging dependency and a FirebaseMessagingService that calls MerhabaApi.registerDevice(token).
3. Create a service account key, set FCM_SERVICE_ACCOUNT_JSON on the server.
4. Add a local system notification channel "merhaba_notices" with the generic text.
Not faked: none of this is wired, and nothing was tested on a device.

Monetization is postponed and not built.
