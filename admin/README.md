# DOOSHAT Admin Control Center

A Google-authenticated administration and support portal for DOOSHAT.

## Deployment
The GitHub Pages workflow publishes this folder at:
https://dooshat.github.io/dooshat/admin/

## Firebase setup required
1. In Firebase Authentication, add `dooshat.github.io` to Authorized domains.
2. Create the dedicated Google account and sign in to DOOSHAT once so Firebase Authentication creates its user.
3. Copy that account's Firebase Authentication UID.
4. In Firestore, create document `admins/{UID}` with fields:
   - `role`: `super_admin`
   - `active`: `true`
5. Publish the repository's `firestore.rules` in Firebase Console only after the app's privacy-rule migration has been tested; do not replace the live rules blindly.

Only a UID with an existing `admins/{UID}` document can enter this portal. Admin documents cannot be created or changed from the app or portal.

## Current modules
- Overview and collection totals
- User account status management
- Post moderation
- Post/story report review
- Support ticket queue with replies and status tracking
- In-app announcements (shown in the app home feed; not push notifications)
- Administrative audit log

## Notes
- Account suspension is stored in `users/{UID}.accountStatus`; the Android app checks this status when returning to the foreground. Full Auth disabling requires a trusted server/Admin SDK.
- Release push notifications are sent by `.github/workflows/notify-release.yml` to the `dooshat_updates` topic. One-time setup: enable the Firebase Cloud Messaging API in Google Cloud, create a service account with the `Firebase Cloud Messaging API Admin` role, create a JSON key, then save the complete JSON as the GitHub Actions repository secret `DOOSHAT_FIREBASE_SERVICE_ACCOUNT`. Never commit that JSON key or paste it into the app. The Android app subscribes signed-in devices to `dooshat_updates`.
