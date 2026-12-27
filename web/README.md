# DOOSHAT Web

The web client uses the existing DOOSHAT Firebase project. It includes email and Google sign-in, account setup, a social feed, media posts, video browsing, stories, friends, private and group chats, audio calls, profile editing, notifications and support tickets.

## Local preview

Run `node serve.mjs` from this directory and open http://127.0.0.1:4173. Firebase SDKs and live data require internet access. Google sign-in requires the origin to be authorized in the existing Firebase project.

## Integration

The root site opens `web/`. The previous download and information page remains at `about.html`. Android Settings opens the web client.

## Verification and limits

JavaScript syntax, the landing page and the local signup/reset interface have been checked. Live sign-in, account creation, Firestore writes, uploads, calls and notification delivery still need testing with real accounts. Calls need microphone access and a secure origin outside localhost.

Browser notifications depend on an open tab and an active Firestore listener. Closed-browser push requires a separate web push setup. Android background delivery has not been verified on a device.

The Android video and story editors and some account, message and platform features still lack full web parity.
