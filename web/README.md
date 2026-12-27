# DOOSHAT Web preview

This preview uses the existing DOOSHAT Firebase project. It includes a feed, text and media posts, reactions, comments, stories, user search, friend requests, private and group conversations, attachments, voice recording, audio calls, profile editing and notification history.

## Local preview

From this directory run `node serve.mjs` and open http://127.0.0.1:4173. Firebase SDKs and live data require internet access. Google sign-in requires an authorized origin in the existing Firebase project.

## Integration

The repository's root page links to `web/`. Android Settings opens the same page. GitHub Pages publishes the repository after changes reach the main branch.

## Verification and limits

JavaScript syntax and the static landing page were checked locally. Live sign-in, Firestore writes, media uploads, cross-device audio calls and notification delivery have not been verified. Browser calls require microphone access and a secure origin outside localhost. Browser notifications depend on an open tab and an active Firestore listener. Closed-browser push requires a separate web push setup.

The client requests notifications through the existing Apps Script endpoint after chat, friend, comment and reaction writes. Browser cross-origin responses may prevent confirmation. Android background delivery and internal notification creation still require end-to-end testing with two accounts and a device.

The Android video and story editing tools, full account onboarding, group management, all message actions and parity with every Android screen remain incomplete.
