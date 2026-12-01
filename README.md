# Decan Movie (Android + Windows Desktop)

**Decan Movie** is a cinema streaming suite built with Kotlin & Jetpack Compose / Compose Multiplatform across **Android** (`:app`) and **Windows 10/11 64-bit Desktop** (`:desktop`), featuring:

- **Movies, Series, Anime & Dramas** discovery, multi-provider catalog search, personal Watchlists, Watch History resume, and organized offline downloads with synchronized `.srt` captions.
- **Dedicated Theater Player** (Movies, Series, Anime, Local Files) with fullscreen mode, seek/volume/speed controls, audio dubs, `.srt` Closed Captions, aspect ratios, and keyboard shortcuts.
- **TikTok-Style Vertical Drama Player (Dramas Only)** with portrait 9:16 staging, episode-by-episode vertical swipe / mouse wheel / arrow key navigation, per-episode resume memory, and next-episode preloading.
- **Independent GitHub Release Updaters** for both Android (`.apk`) and Windows Desktop (`.exe` / `.msi` / `-Portable.zip` with SHA-256 verification).

---

## Documentation
- [Windows Installation Guide](docs/WINDOWS_INSTALLATION.md)
- [User Guide (Desktop & Playback Modes)](docs/USER_GUIDE.md)
- [Developer & Build Guide](docs/DEVELOPER_GUIDE.md)

---

## Download Builds & Automated GitHub Releases

1. **Windows Desktop (`windows-latest` CI)**:
   - Every push/PR runs `.github/workflows/windows-desktop-build.yml` to test and build **`Decan-Movie-Setup.exe`**, **`Decan-Movie-Setup.msi`**, and **`Decan-Movie-Portable.zip`**.
   - Tagging a release (`v*`) triggers the Android release followed by **Release Decan Movie Windows Desktop** (`workflow_run`), which attaches the Windows installers, portable ZIP, and `windows-checksums-sha256.txt` to the GitHub Release alongside the signed Android release APK & AAB.
2. **Android APK (`ubuntu-latest` CI)**:
   - Open **Actions → Build Decan Movie APK** to download **`decan-movie-debug-apk`** from workflow artifacts.
   - Tag and push a version (`git tag v1.1.0 && git push origin v1.1.0`), **or** open **Actions → Release Decan Movie → Run workflow** to publish the signed release APK (`decan-movie-<tag>-release.apk`) and AAB (`decan-movie-<tag>.aab`), with a secondary `-debug.apk` asset.

> **Note on Firebase & Google Sign-In (Android):** `app/google-services.json` is excluded from the repository (`.gitignore`). Local and CI builds without `GOOGLE_SERVICES_JSON` still compile cleanly using a fallback placeholder resource, and Google Sign-In reports *"Sign-in unavailable in this build"*. Provide the repository secret **`GOOGLE_SERVICES_JSON`** to enable Google Sign-In and Firestore cloud sync in CI builds.

---

## Integrated Features & APIs

- **Dedicated Theater Player**: Powered by AndroidX Media3 (`ExoPlayer`) on Android and JavaFX / optional `libvlc` (`vlcj`) on Windows Desktop with `-10s`/`+10s` seek, Next/Prev Episode, synchronized `.srt` Closed Captions (`CC`) with custom styling & timing offset, resolution/track switcher, speed (`0.5x–2.0x`), Fit/Fill/16:9/21:9 aspect modes, PiP, and external player handoff.
- **TikTok-Style Vertical Drama Player**: Dedicated vertical swipe feed exclusively for episodic dramas (`DramaExperienceDetector`), retaining per-episode resume timestamps and preloading upcoming episodes.
- **Structured Offline Downloads**: Automatically saves downloads under `Downloads/DecanMovie/<Movies|Series|Anime|Dramas>/<Title>/Season XX/` alongside matching `.srt` subtitle files via WorkManager resumable HTTP `Range` downloads.
- **TMDb (Optional Debug Token or Server Proxy) + Jikan/AniList/TVMaze + iTunes**: Multi-source catalog discovery, Top Rankings, genre/region filters, 6-hour disk-cached rails, recommendations, and fast multi-provider search (with third-party stream sources disabled by default behind `ENABLE_THIRD_PARTY_SOURCES=false`).

