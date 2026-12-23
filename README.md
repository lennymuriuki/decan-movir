# Decan Movie (Android)

**Decan Movie** is a cinema streaming and offline theater application built natively for **Android** (`:app`) with Kotlin and Jetpack Compose Material 3, featuring:

- **Movies, Series, Anime & Dramas** discovery, multi-provider catalog search, personal Watchlists synced with Cloud Firestore, Watch History resume, and organized offline downloads with synchronized `.srt` captions.
- **Dedicated Theater Player** powered by AndroidX Media3 (`ExoPlayer`) with fullscreen mode, touch gestures (brightness, volume, horizontal seek, double-tap +/-10s & play/pause), audio dubs, `.srt` Closed Captions, Picture-in-Picture, and external player handoff.
- **TikTok-Style Vertical Drama Player (Dramas Only)** with portrait 9:16 staging, episode-by-episode vertical swipe navigation, per-episode resume memory, and next-episode preloading.
- **Offline Library & Phone Videos** organizing downloaded series (`Series -> Seasons -> Episodes`), movies, and device-local MediaStore/SAF folders with seamless Android Back restoration.

---

## Documentation
- [User Guide (Mobile & Playback Modes)](docs/USER_GUIDE.md)
- [Developer & Build Guide](docs/DEVELOPER_GUIDE.md)

---

## Download Builds & Automated GitHub Releases

1. **Android APK (`ubuntu-latest` CI)**:
   - Open **Actions → Build Decan Movie APK** to download **`decan-movie-debug-apk`** from workflow artifacts.
   - Tag and push a version (`git tag v1.1.0 && git push origin v1.1.0`), **or** open **Actions → Release Decan Movie → Run workflow** to publish the signed release APK (`decan-movie-<tag>-release.apk`) and AAB (`decan-movie-<tag>.aab`), with a secondary `-debug.apk` asset.

> **Note on Firebase & Google Sign-In (Android):** `app/google-services.json` is excluded from Git tracking (`.gitignore`). Local and CI builds without `GOOGLE_SERVICES_JSON` still compile cleanly using a fallback placeholder resource, and Google Sign-In reports *"Sign-in unavailable in this build"*. Provide `app/google-services.json` locally or set the GitHub repository secret **`GOOGLE_SERVICES_JSON`** to enable Google Sign-In and Firestore cloud sync.

---

## Integrated Features & APIs

- **Dedicated Theater Player**: Powered by AndroidX Media3 (`ExoPlayer`) with `-10s`/`+10s` seek, Next/Prev Episode, synchronized `.srt` Closed Captions (`CC`) with custom styling & timing offset, resolution/track switcher, speed (`0.5x–2.0x`), Fit/Fill aspect modes, PiP, and external player handoff.
- **TikTok-Style Vertical Drama Player**: Dedicated vertical swipe feed exclusively for episodic dramas (`DramaExperienceDetector`), retaining per-episode resume timestamps and preloading upcoming episodes.
- **Structured Offline Downloads**: Automatically saves downloads under `Downloads/DecanMovie/<Movies|Series|Anime|Dramas>/<Title>/Season XX/` alongside matching `.srt` subtitle files via WorkManager resumable HTTP `Range` downloads.
- **TMDb (Optional Debug Token or Server Proxy) + Jikan/AniList/TVMaze + iTunes**: Multi-source catalog discovery, Top Rankings, genre/region filters, 6-hour disk-cached rails, recommendations, and fast multi-provider search (with third-party stream sources enabled by default via `ENABLE_THIRD_PARTY_SOURCES=true`, overridable via Gradle property or environment variable).
