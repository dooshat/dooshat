# DOOSHAT Web

Browser client for the existing DOOSHAT Firebase project. The local implementation includes a feed, text and media posts, reactions, comments, stories, user search, friend requests, private and group conversations, attachments, voice recording, audio calls, profile editing and notification history.

## Local preview

With Node.js installed, run `node dooshat-web/serve.mjs` from the workspace root. Open http://127.0.0.1:4173. The static shell loads locally. Firebase SDKs and live data require internet access. Google sign-in requires the site's origin to be authorized in the existing Firebase project.

## Repository integration

Copy this directory into the DOOSHAT repository as `web/`. From the repository root, `git apply web/android-browser-button.patch` adds the browser entry to Android Settings. The button points to https://dooshat.github.io/dooshat/web/. The development server, README and patch need not be published.

## Verification and limits

JavaScript syntax and the static landing page were checked locally. Live sign-in, Firestore writes, media uploads, cross-device audio calls and notification delivery have not been verified. Browser calls require microphone access and a secure origin outside localhost. Browser notifications here depend on an open tab and an active Firestore listener. Closed-browser push requires a separate web push setup.

The client requests notifications through the existing Apps Script endpoint after chat, friend, comment and reaction writes. Browser cross-origin responses may prevent confirmation. Android background delivery and internal notification creation still require end-to-end testing with two accounts and a device.

The Android video and story editing tools, full account onboarding, group management, all message actions, and parity with every Android screen remain incomplete. No changes were deployed to GitHub or Firebase.
