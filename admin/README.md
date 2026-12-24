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
5. Publish the repository's `firestore.rules` in Firebase Console.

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
- Push notifications require a trusted server/Cloud Functions or another secure server-side sender. This browser-only portal deliberately does not expose FCM server credentials.
