# DOOSHAT Google Apps Script push gateway

This is a Google Apps Script web endpoint for sending FCM HTTP v1 notifications and storing each event in the recipient's private notification feed.

## One-time setup

1. Open https://script.google.com/ and create a standalone project named **DOOSHAT Push Gateway**.
2. Replace the default Code.gs with the contents of this folder's Code.gs.
3. In **Project Settings → Script Properties**, add `FIREBASE_API_KEY` with the Web API key from Firebase Console → Project settings → General → Web API Key. This is a Firebase client API key, not a service-account private key.
4. In **Project Settings → Show "appsscript.json" manifest file**, replace/add the manifest scopes from appsscript.json in this folder.
5. In Google Cloud Console for project `eldoshm`, enable **Firebase Cloud Messaging API** and ensure the Google account that owns the script has:
   - Firebase Cloud Messaging API Admin (to send FCM messages)
   - Cloud Datastore User (to read chat/message/device-token documents and create notification-feed records)
6. Deploy → New deployment → Web app. Execute as **Me**. Set access to **Anyone**. Copy the Web app URL.
7. Keep the URL private until it is added to the Android client. The endpoint verifies Firebase ID tokens. Chat notifications check chat membership and the committed message sender/recipient. Post-comment and post-reaction notifications validate the committed comment/reaction against its author and the post owner before sending. Friend-request events validate the committed request document and its sender/recipient/status. The `admin_test_update` action checks `admins/{uid}` and only sends when `role` is `super_admin` and `active` is `true`; ordinary users are rejected server-side.

## Notes

- This does not require a service-account JSON file or a paid Firebase plan.
- Apps Script and Google APIs have quotas and can change their free limits. This is best-effort, not a contractual 100%-free guarantee.
- Notification delivery depends on recipient permission, network, Android battery restrictions, and FCM delivery.
- The script writes notification records to `users/{recipientUid}/notifications/{notificationId}` and sends high-priority FCM data messages for private messages, post comments, post reactions, friend requests, and friend-request acceptances.
- The app reads this private feed from the bell on the home header. Message notifications show an in-app banner with the sender's profile photo while DOOSHAT is open; the system notification is used when the app is in the background.
- After updating `Code.gs`, you must publish a new version of the existing Apps Script Web App deployment. A GitHub commit alone does not update the live Google Apps Script deployment.


## Admin-only test update notification

The gateway also accepts an authenticated test request:
- JSON body: `{"action":"admin_test_update","idToken":"<current Firebase ID token>"}`
- The Firebase UID from the verified token must have an `admins/{uid}` document with `role: "super_admin"` and `active: true`.
- It sends a clearly labeled test notification to the `dooshat_updates` topic.
- Do not expose a service-account key or GitHub token to the browser. The Apps Script owner OAuth token is used server-side.


## 12-hour story expiry cleanup

1. Copy the latest `Code.gs` and `appsscript.json` from this folder into the existing **DOOSHAT Push Gateway** Apps Script project.
2. In **Project Settings → Script Properties**, add:
   - `CLOUDINARY_API_KEY`
   - `CLOUDINARY_API_SECRET`
   - `CLOUDINARY_CLOUD_NAME` = `udivymfz` (optional; this is the current app cloud name)
3. In the Apps Script editor, select and run `installStoryExpiryCleanupTrigger` once. Approve the requested permissions. It installs a trigger that checks every 5 minutes.
4. Deploy → Manage deployments → Edit the existing Web App deployment and publish a new version so the server uses the updated code.

The cleanup queries Firestore stories with `expiresAt` at or before the current time, removes their Cloudinary image/video and thumbnail assets when the Cloudinary API credentials are present, then deletes the Firestore story document. Without the Cloudinary API key and secret, the server logs a warning and leaves the media asset in Cloudinary; the story document is still removed. The app independently hides expired stories immediately at the 12-hour cutoff.


## Important: publish the updated Firestore rules

The Android app repository's root `firestore.rules` file includes the current story permissions and the private per-user notification feed rules. Those rules do not go live just because the file was committed to GitHub. Open Firebase Console → Firestore Database → Rules, replace the rules with the current root `firestore.rules`, then click **Publish**. Until this is published, Firebase can reject new stories or notification-feed reads/updates with `PERMISSION_DENIED`.
