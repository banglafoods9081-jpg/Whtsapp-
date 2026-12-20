# ZAPP Messenger

ZAPP Messenger is a native Android messaging application built with **Kotlin**, **Jetpack Compose**, **Material 3**, **CameraX**, **Credential Manager (Google Sign-In)**, and **Cloud Firestore**.

## Architecture Overview

- **UI Layer**: Jetpack Compose + Material 3 with adaptive `NavigationBar` (phones) and `NavigationRail` (tablets/foldables) across **Chats**, **Updates**, **Communities**, **Calls**, and **Settings**.
- **Authentication**: Firebase Auth + Jetpack Credential Manager (`GetSignInWithGoogleOption` & silent `GetGoogleIdOption`).
- **Real-Time Database**: Cloud Firestore Enterprise (`R.string.firestore_database_id`) with zero-trust `firestore.rules`, PII isolation (`/users/{uid}/private/prefs`), and denormalized authorization metadata on subcollections.
- **Calling & Media**: Firestore WebRTC signaling (`/calls/{callId}` + `/candidates/{candidateId}`), CameraX video preview, `AudioManager` speaker/mute controls, Android Photo Picker (`PickVisualMedia`), `FileProvider` camera capture, and voice note recording (`MediaRecorder` / `MediaPlayer`).
- **Backend Assets**: Includes `firestore.rules`, `storage.rules`, `firestore.indexes.json`, `firebase-blueprint.json`, and `functions/src/index.ts` (Cloud Functions for FCM & 24-hour status cleanup).

## Configuring Firebase

1. **Firestore & Google Sign-In**: Already provisioned in `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml`.
2. **Optional Firebase Console Add-ons**:
   - **Firebase Storage**: Enable Storage in the Firebase Console and deploy `storage.rules` (`firebase deploy --only storage`) for large video/PDF cloud uploads.
   - **Firebase Cloud Messaging & Cloud Functions**: Upgrade to Blaze plan if deploying `functions/src/index.ts`:
     ```bash
     cd functions && npm install && npm run build && firebase deploy --only functions
     ```
   - **Phone OTP Auth**: Enable the Phone provider in Firebase Console -> Authentication -> Sign-in method if you choose to add SMS OTP alongside Google Sign-In.

## Android Package ID

The Android package ID (`applicationId`) is configured in `app/build.gradle.kts`:

```kotlin
defaultConfig {
    applicationId = "com.aistudio.zappmessenger.rkpwmq"
}
```

If you connect your own Firebase project, register this `applicationId` and your keystore's SHA-1/SHA-256 fingerprints in Firebase Console, then replace `app/google-services.json`.

## Pushing to GitHub & Building the APK via GitHub Actions

1. Initialize and push to GitHub (never commit `.env`, `debug.keystore`, or private service account keys):
   ```bash
   git init
   git add .
   git commit -m "Initial ZAPP Messenger project"
   git branch -M main
   git remote add origin https://github.com/<your-user>/<your-repo>.git
   git push -u origin main
   ```
2. GitHub Actions automatically runs `.github/workflows/android-build.yml` on every push to `main` or manual `workflow_dispatch`.
3. Download the APK:
   - Open your repository on GitHub -> **Actions** -> select the latest **Build ZAPP Messenger Android APK** run.
   - Under **Artifacts**, download **`ZAPP-Messenger-APK`** (`app/build/outputs/apk/debug/app-debug.apk`).

## Building a Signed Release APK Locally

Provide signing credentials via environment variables (never hardcode passwords in `build.gradle.kts`):

```bash
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password
./gradlew :app:assembleRelease
```

The release APK is generated at `app/build/outputs/apk/release/app-release.apk`.
