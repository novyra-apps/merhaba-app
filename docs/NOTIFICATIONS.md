# Notifications (phase 09)

## What exists
- Server stores every notice (warning, sanction, appeal decision) and exposes GET /v1/me/notifications, POST /v1/me/notifications/read, PUT/DELETE /v1/me/device. Restricted users can read them.
- Push text is always generic ("You have a new notice"). Details only show inside the app.
- FCM v1 sender is built in (no extra dependency). It stays off until FCM_SERVICE_ACCOUNT_JSON is set (env only).
- Android: in-app notices screen, unread count in the home menu, one fetch on launch and on page change (no polling), mark read on open.

## Not done (needs Ahmad's free Firebase project)
1. Create a Firebase project (Spark plan, free) and add the Android app com.marhaba.app with the SHA-1.
2. Put google-services.json in apps/android/app/ and add the Firebase messaging dependency and a FirebaseMessagingService that calls MerhabaApi.registerDevice(token).
3. Create a service account key, set FCM_SERVICE_ACCOUNT_JSON on the server.
4. Add a local system notification channel "merhaba_notices" with the generic text.
Not faked: none of this is wired, and nothing was tested on a device.

Monetization is postponed and not built.
