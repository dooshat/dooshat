# DOOSHAT Google Apps Script push gateway

This is a free-quota Google Apps Script web endpoint for sending FCM HTTP v1 notifications after a private chat message is committed.

## One-time setup

1. Open https://script.google.com/ and create a standalone project named **DOOSHAT Push Gateway**.
2. Replace the default Code.gs with the contents of this folder's Code.gs.
3. In **Project Settings → Script Properties**, add `FIREBASE_API_KEY` with the Web API key from Firebase Console → Project settings → General → Web API Key. This is a Firebase client API key, not a service-account private key.
4. In **Project Settings → Show "appsscript.json" manifest file**, replace/add the manifest scopes from appsscript.json in this folder.
5. In Google Cloud Console for project `eldoshm`, enable **Firebase Cloud Messaging API** and ensure the Google account that owns the script has:
   - Firebase Cloud Messaging API Admin (to send FCM messages)
   - Cloud Datastore Viewer (to read chat/message/device-token documents)
6. Deploy → New deployment → Web app. Execute as **Me**. Set access to **Anyone**. Copy the Web app URL.
7. Keep the URL private until it is added to the Android client. The endpoint verifies Firebase ID tokens. Chat notifications additionally check chat membership and the committed message sender/recipient. The `admin_test_update` action checks `admins/{uid}` and only sends when `role` is `super_admin` and `active` is `true`; ordinary users are rejected server-side.

## Notes

- This does not require a service-account JSON file or a paid Firebase plan.
- Apps Script and Google APIs have quotas and can change their free limits. This is best-effort, not a contractual 100%-free guarantee.
- Notification delivery depends on recipient permission, network, Android battery restrictions, and FCM delivery.
- The script sends a high-priority data message so the Android app's FirebaseMessagingService can show a notification even when the app is backgrounded.


## Admin-only test update notification

The gateway also accepts an authenticated test request:
- JSON body: `{"action":"admin_test_update","idToken":"<current Firebase ID token>"}`
- The Firebase UID from the verified token must have an `admins/{uid}` document with `role: "super_admin"` and `active: true`.
- It sends a clearly labeled test notification to the `dooshat_updates` topic.
- Do not expose a service-account key or GitHub token to the browser. The Apps Script owner OAuth token is used server-side.
