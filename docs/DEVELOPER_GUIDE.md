# Decan Movie — Developer & Build Guide

## Project Structure
- `:app` — Android Jetpack Compose (Material 3) application featuring Media3/ExoPlayer, TikTok-style Vertical Drama Pager, multi-provider catalog clients, WorkManager resumable downloads, Phone Videos MediaStore/SAF browser, and Firebase Auth (Google Sign-In) + Firestore watchlist sync.

## Local Development Commands

### Android Module Verification
```bash
gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon
```

## GitHub Actions CI/CD Workflows & Signing Secrets

### Required Repository Secrets
- **`DEBUG_KEYSTORE_BASE64`** (Required for all Android CI builds): Base64-encoded `debug.keystore`. CI fails loudly if this secret is missing so debug builds always use a consistent SHA-1 for Firebase/Google Sign-In.
  ```bash
  base64 -w 0 debug.keystore   # Linux/Git Bash -> paste into DEBUG_KEYSTORE_BASE64
  ```
- **`SIGNING_KEY_BASE64`**, **`STORE_PASSWORD`**, **`KEY_PASSWORD`** (Required for Android Release workflow): Base64-encoded upload/release `.jks` keystore (`alias: upload`) and passwords.
- **`GOOGLE_SERVICES_JSON`** (Optional for CI, ignored in Git): Contents (or Base64) of `app/google-services.json`. Without it, `:app` compiles cleanly with a placeholder client ID and disables Google Sign-In at runtime.
- **`TMDB_ACCESS_TOKEN`** (Debug only) / **`TMDB_PROXY_BASE_URL`** (Recommended for release): Release builds strip `TMDB_ACCESS_TOKEN`; set `TMDB_PROXY_BASE_URL` to route TMDb requests through a server proxy.

### Registering Debug & Release SHA-1 Fingerprints in Firebase
Google Sign-In (`CredentialManager`) and Firebase Auth reject OAuth tokens unless the signing certificate's SHA-1 matches an Android OAuth client registered in Firebase:
1. Extract the **Debug SHA-1** and **Release SHA-1**:
   ```bash
   keytool -list -v -keystore debug.keystore -alias androiddebugkey -storepass android -keypass android | grep -E "SHA1:|SHA256:"
   keytool -list -v -keystore my-upload-key.jks -alias upload | grep -E "SHA1:|SHA256:"
   ```
2. Open **Firebase Console → Project Settings → Your apps → `com.aistudio.decanmovie.xkqmvz` → Add fingerprint** and add **both** SHA-1 (and SHA-256) fingerprints.
3. Re-download `google-services.json` from Firebase Console, update your local file (gitignored) and the GitHub **`GOOGLE_SERVICES_JSON`** secret.
4. For Google Play App Signing, also copy the **App signing key certificate SHA-1** from Play Console and register it in Firebase.

### Workflow Files
- `.github/workflows/android-build.yml` — Restores `DEBUG_KEYSTORE_BASE64`, runs `:app:testDebugUnitTest` before `:app:assembleDebug`, and uploads debug APK artifact.
- `.github/workflows/android-release.yml` — Runs on tag `v*` or `workflow_dispatch`; runs unit tests, builds signed Release APK/AAB (R8 minified) + `-debug.apk`, generates `checksums-sha256.txt`, and creates/updates the GitHub Release.
