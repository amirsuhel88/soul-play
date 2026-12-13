# Soul Play

Offline-first Android music player (`com.amir.musicplayer`) built with Kotlin, Jetpack Compose, Material 3 Expressive, Android Media3 ExoPlayer, Room, DataStore, Hilt, Coil, and Jetpack Glance.

## Features

- **Library Engine:** Scoped-storage MediaStore synchronization into Room (`TrackEntity`, `AlbumEntity`, `ArtistEntity`, `FavoriteEntity`) with incremental diffing, folder hierarchy extraction, and `ContentObserver` auto-sync.
- **Playback Architecture:** Foreground `MediaLibraryService` backed by Media3 `ExoPlayer` (`USAGE_MEDIA`, audio focus, becoming-noisy headset handling, wake lock, configurable audio offload), sleep timer with 5 s fade-out, playback speed/pitch tuning, configurable crossfade transitions (`0–12 s` / gapless), queue resumption via Proto DataStore, and Android Auto / Wear OS browse tree.
- **Material 3 Expressive UI:** Dynamic album-art theming (`Palette` + WCAG >= 4.5:1 contrast), adaptive navigation (`Songs`, `Albums`, `Artists`, `Folders`, `Playlists`, `Settings`), `AnchoredDraggable` Now Playing sheet with `MorphingArtwork`, and 64-band FFT audio visualizer.
- **Playlists, Queue & DSP:** Custom Room playlists, Fisher-Yates shuffle with played history, drag-and-drop queue reordering, and service-owned `Equalizer`, `BassBoost`, `Virtualizer`, and `LoudnessEnhancer` with saved presets.
- **Lyrics, Cast & Widgets:** Multi-format LRC + embedded `SYLT`/`USLT`/FLAC/MP4 lyrics parser, karaoke auto-scroll panel, optional LRCLIB lookup, Media3 `CastPlayer` routing, and Jetpack Glance home-screen playback widget.

## Build & Verification

- **Requirements:** JDK 17+, Android SDK (`compileSdk = 37`, `minSdk = 26`, `targetSdk = 37`).
- **Debug checks & unit tests:**
  ```bash
  ./gradlew ktlintCheck detekt lintDebug testDebugUnitTest
  ```
- **Instrumented tests (connected device/emulator):**
  ```bash
  ./gradlew connectedDebugAndroidTest
  ```
- **Release APK & App Bundle (R8 minified + resource shrunk):**
  ```bash
  ./gradlew lintRelease assembleRelease bundleRelease
  ```
  Outputs are written to `app/build/outputs/apk/release/` and `app/build/outputs/bundle/release/` (with R8 mapping in `app/build/outputs/mapping/release/mapping.txt`).

### Optional Release Signing

Release builds compile unsigned by default. To produce a signed release APK/AAB without committing credentials, pass Gradle properties (`-P`) or environment variables:

- `RELEASE_STORE_FILE`
- `RELEASE_STORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

## Documentation

- [PROGRESS.md](./PROGRESS.md) — Current project status, phase percentages, and session logs
- [Gemini.md](./Gemini.md) — Engineering standards, architecture rules, and plan index
- [docs/plan.md](./docs/plan.md) — Master implementation roadmap
- [docs/device-test-matrix.md](./docs/device-test-matrix.md) — Automated and device QA matrix
- [docs/adr/](./docs/adr/) — Architecture decision records
