# shh — Zero-Knowledge Password & Secret Note Manager

Zero-knowledge Android password and secret note manager built with Kotlin, Jetpack Compose (Material 3), Firebase Authentication (Google Sign-In via Android Credential Manager), and offline-first Cloud Firestore.

## Wiring Firebase (Required Before Running Sign-In / Sync)

`app/google-services.json` is currently a placeholder so the project compiles cleanly out of the box. Before running on a device or emulator:

1. Create a Firebase project in the [Firebase Console](https://console.firebase.google.com/).
2. Register an Android app with package name **`com.kronoidz.shh`** and add your debug/release **SHA-1** (and SHA-256) signing fingerprints.
3. Download the real **`google-services.json`** and replace `app/google-services.json`.
   - Ensure the downloaded `google-services.json` includes an `oauth_client` entry with `"client_type": 3` (Web Client ID) so `com.google.gms.google-services` generates `R.string.default_web_client_id` for Credential Manager.
4. Enable **Authentication → Sign-in method → Google**.
5. Create a **Cloud Firestore** database and apply user-scoped security rules:

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /users/{userId}/crypto/{docId} {
      allow read, write: if request.auth != null && request.auth.uid == userId;
    }
    match /users/{userId}/items/{itemId} {
      allow read, write: if request.auth != null && request.auth.uid == userId;
    }
  }
}
```

## Build & Test

```bash
./gradlew testDebugUnitTest assembleDebug
```
