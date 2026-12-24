# DOOSHAT

**DOOSHAT** is a social networking Android app with a public GitHub Pages website and a secured administration/support portal.

## Project links
- Website: https://dooshat.github.io/dooshat/
- Admin & Support Center: https://dooshat.github.io/dooshat/admin/
- Android releases: https://github.com/dooshat/dooshat/releases/latest
- Build history: https://github.com/dooshat/dooshat/actions

## Repository structure

```
admin/                         Google-authenticated admin portal
  index.html                   Admin portal shell
  styles.css                   Responsive dashboard design
  app.js                       Firebase Auth + Firestore modules
  firebase-config.js           Public Firebase web configuration
  README.md                    Admin setup instructions
assets/
  admin-icons/                 Admin SVG icon set and icon notes
  ui-icons/                    General interface SVG icons
  uploads/                     Uploaded JPG/PNG media assets
  archives/                    Original design/icon ZIP archives
  dooshat-logo-black.png       Main website/app mark
  dooshat-logo-white.png       Light-surface logo variant
app/
  src/main/java/               Android application source
  src/main/res/drawable/       Native Android vector icons
  src/main/res/drawable-nodpi/ Native app logos
  google-services.json         Android Firebase configuration
config/firebase/               Archived duplicate Firebase config
scripts/apps-script/           Optional automation scripts
firestore.rules                Firestore security rules source
index.html                     Public DOOSHAT website
.github/workflows/             Android build, security scan, and Pages deployment
```

## Admin setup
The admin portal uses Google sign-in and checks for an active Firestore document at `admins/{Firebase Auth UID}`. Admin documents must be provisioned by the project owner in Firebase Console; the portal cannot grant itself admin access.

Required fields:
- `role: "super_admin"`
- `active: true`

See [admin/README.md](admin/README.md) for setup steps.

## Important security notes
- Publish `firestore.rules` in Firebase Console after reviewing the changes.
- Add `dooshat.github.io` to Firebase Authentication's authorized domains for web Google sign-in.
- Support tickets and in-app announcements are stored in Firestore.
- Push notifications require a trusted server-side sender; no FCM server key is embedded in the website or Android client.
- Account suspension is checked by the Android app when it returns to the foreground. Full Firebase Auth account disabling requires a trusted server/Admin SDK.

## Android
- Package: `com.dooshat.social`
- Firebase project: `eldoshm`
- GitHub Actions builds the Android package from the `main` branch.
