# Decan Movie — Developer & Build Guide

## Multi-Module Project Structure
- `:app` — Existing Android Jetpack Compose application (Media3/ExoPlayer, TikTok-style Vertical Drama Pager, MovieBox/Jikan/AniList/iTunes clients, Firebase Firestore watchlist sync, Android APK GitHub updater).
- `:desktop` — Standalone Kotlin + Compose Multiplatform Desktop (`1.12.2`) + JavaFX 21 Media (`javafx-media`, `javafx-swing`) application targeting Windows 10/11 (x64).

### Key `:desktop` Packages
- `com.decanmovie.desktop.MainKt` — Undecorated Compose Desktop shell (`DecanDesktopShell`), custom draggable title bar, system tray lifecycle, global shortcuts.
- `com.decanmovie.desktop.model` — `DesktopDestination`, `Movie`, `DramaExperienceDetector`, `DesktopSettings`, `DownloadTaskState`, `WatchlistEntry`, `PlaybackHistoryItem`.
- `com.decanmovie.desktop.platform` — `WindowsAppPaths`, `WindowsSystemHelper` (native file/folder pickers, Explorer integration, HKCU startup registry, `.exe`/`.msi` installer launcher), `DesktopTrayAndNotifier`.
- `com.decanmovie.desktop.data.remote` — `MovieBoxEngine`, `JikanTvMazeService`, `ItunesMovieClient`, `DesktopMovieCatalogRepository`, `DesktopGitHubUpdateRepository`.
- `com.decanmovie.desktop.data.download` — `DesktopDownloadManager` (structured category/season folders, HTTP `Range` resume, `.part` atomic writes, `.srt` pairing).
- `com.decanmovie.desktop.media` — `DesktopImageLoader` (LRU + disk cache) & `DesktopMediaController` / `DesktopVideoSurface` (JavaFX `MediaPlayer` inside Swing `JFXPanel`).
- `com.decanmovie.desktop.ui` — `DecanDesktopTheme`, `DesktopComponents`, and modular screens (`HomeScreen`, `CatalogBrowseScreen`, `SearchScreen`, `MovieDetailScreen`, `DesktopTheaterPlayerScreen`, `DesktopVerticalDramaPlayerScreen`, `LibraryScreens`, `SettingsAndUpdateScreens`).

## Local Development Commands

### Desktop (Current Host OS)
```bash
# Compile Desktop module and generate multi-res Windows .ico / .png icon
gradle :desktop:compileKotlin :desktop:generateDesktopIcon --no-daemon

# Run Desktop unit + headless Compose UI tests
gradle :desktop:test --no-daemon

# Build distributable app-image & Portable ZIP
gradle :desktop:packagePortableZip --no-daemon
```

### Windows Target Packaging (On Windows x64 with WiX Toolset installed)
```powershell
gradle :desktop:test :desktop:packageExe :desktop:packageMsi :desktop:packagePortableZip --no-daemon -PtargetOs=windows -PappVersionName=1.1.0
```
Outputs:
- `desktop/build/compose/binaries/main/exe/*.exe` (Windows Installer `.exe`)
- `desktop/build/compose/binaries/main/msi/*.msi` (Windows Installer `.msi`)
- `desktop/build/distributions/Decan-Movie-Portable.zip` (Portable ZIP)

### Android Module Verification
```bash
gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon
```

## GitHub Actions CI/CD Workflows & Signing Secrets

### Required Repository Secrets
- **`DEBUG_KEYSTORE_BASE64`** (Required for all Android CI builds): Base64-encoded `debug.keystore`. CI fails loudly if this secret is missing so debug builds always use a consistent SHA-1 for Firebase/Google Sign-In and updater signature checks.
  ```bash
  base64 -w 0 debug.keystore   # Linux/Git Bash -> paste into DEBUG_KEYSTORE_BASE64
  ```
- **`SIGNING_KEY_BASE64`**, **`STORE_PASSWORD`**, **`KEY_PASSWORD`** (Required for Android Release workflow): Base64-encoded upload/release `.jks` keystore (`alias: upload`) and passwords. Every release MUST be signed with the exact same key so in-app APK signature verification passes.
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
- `.github/workflows/windows-desktop-build.yml` — Runs `:desktop:test`, `:desktop:packageExe`, `:desktop:packageMsi`, `:desktop:packagePortableZip` on `windows-latest`.
- `.github/workflows/windows-desktop-release.yml` — Runs automatically after `android-release` completes (`workflow_run`) or via manual `workflow_dispatch`, attaching Windows `.exe`, `.msi`, `-Portable.zip`, and `windows-checksums-sha256.txt` with retry-safe upload.

