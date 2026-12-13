# Android Music Player — Progress Tracker

> **Plan Index:** [Gemini.md](./Gemini.md) | **Source Plan:** `docs/plan.md` (read only the active phase line range)
> **Allowed Phase Statuses:** `Pending` | `In Progress` | `Done` | `Blocked`

## Project Dashboard
- **Overall Completion:** 74%
- **Active Phase:** Phase 7 — Synchronized Lyrics & Ecosystem Features (`docs/plan.md` lines `1279–1288`) — In Progress (7.1 complete)
- **Active Blockers:** None (API 26 emulator/device, Pixel/Xiaomi, Bluetooth headset, Android Auto DHU, and paired watch hardware not present locally for manual matrix checks).
- **Next Action:** Confirm starting Phase 7 (`docs/plan.md` lines `1279–1288`), and optionally run manual API 26 / OEM / EQ listening checks.

## Phase Summary

| Phase | Plan Lines | Status | Completion | Active Blockers | Technical Artifact Summary |
| --- | --- | --- | ---: | --- | --- |
| Phase 1: Music Scanning and Library Engine | `511–700` | In Progress | 95% | Needs API 26 manual check | Implemented `:app` Gradle catalog (AGP 9.2.1, Hilt, Room 2.8.5 with exported schema, Coil 3.4.0, DataStore, ktlint/Detekt), `MediaStoreScanner` incremental sync + `MediaStoreObserver` + `ArtworkLoader`, and `PermissionGate` + temporary Songs/Albums/Artists Compose UI for **Soul Play**. Verified 10 JVM unit tests, 5 instrumented Room/sync tests, lint, ktlint, Detekt, and live install/scan on `SM-A528B` (Android 14 / API 34). |
| Phase 2: Media3 ExoPlayer & Playback Architecture | `701–878` | In Progress | 95% | Needs API 26 check | Implemented `PlaybackService` (`MediaSessionService`) with `ExoPlayerFactory` (`USAGE_MEDIA`, `CONTENT_TYPE_MUSIC`, `DefaultLoadControl`, audio focus/noisy handling, `WAKE_LOCK`, DataStore-backed audio offload preference), `PlaybackSessionCallback` (Room URI resolution + caller/command guard), `PlaybackErrorSkipPolicy` (3-error guard + rescan trigger), `MediaControllerPlayerController` (separate `PositionState` 250 ms ticker, cold-start command queue, reconnect), and `LibraryScreen` tap-to-play + mini transport bar + error snackbar. Verified 31/31 JVM unit tests, 9/9 instrumented tests on `SM-A528B` API 34, ktlint, detekt, and lintDebug. |
| Phase 3: Modern UI with Material 3 Expressive Design | `879–1078` | In Progress | 95% | Needs API 26 check | Implemented dynamic album-art theming (`SeedColorExtractor` with Palette, `ColorSchemeFactory` with 20-seed WCAG >= 4.5:1 contrast net, `ThemeViewModel` `LruCache` + 150 ms skip debounce + DataStore seed restore, `SoulPlayTheme` / `NowPlayingTheme`), type-safe Navigation Compose (`Library`, `Album`, `Artist`, `Settings`, placeholders) with `WindowSizeClass` adaptive tabs/rail & `LazyVerticalGrid`, `AnchoredDraggable` `NowPlayingSheet` (`MorphingArtwork`, Queue panel, TalkBack semantics, status bar luminance switch), `ExpressiveButtons` springs + `AnimatedVectorDrawable` play/pause morphing, and 64-band FFT `AudioWaveformVisualizer` fed via ExoPlayer `TeeAudioProcessor` (`PcmSpectrumBridge`). Verified `ktlintCheck`, `detekt`, `lintDebug`, 43/43 JVM/Compose UI tests, and 9/9 instrumented tests on `SM-A528B` API 34. |
| Phase 4: Background Playback, Notifications & System MediaSession | `1079–1260` | In Progress | 90% | Needs API 26 / OEM / DHU manual checks | Migrated `PlaybackService` to `MediaLibraryService` with `PlaybackServiceLifecyclePolicy` (`onTaskRemoved`, `STATE_ENDED` stop), `ForegroundServiceStartNotAllowedException` notice + battery help, non-blocking first-playback `POST_NOTIFICATIONS` + Settings deep-link, `PlaybackSessionCallback` (`onConnect` trust validation, `TOGGLE_FAVORITE`, `onPlaybackResumption` via `DataStorePlaybackResumptionStore`, voice search), `DefaultMediaNotificationProvider` (`ic_stat_music`, `MainActivity` Now Playing tap launch), `AppBitmapLoader` (512 px `ArtworkLoader`), and `MediaLibraryBrowser` (5-folder Android Auto tree + paging/search). Verified `ktlintCheck`, `detekt`, `lintDebug`, 58/58 JVM tests, and 11/11 instrumented tests on `SM-A528B` API 34. |
| Phase 5: Playlists, Favorites, Shuffle & Queue Logic | `1261–1268` | In Progress | 95% | Needs API 26 check | Implemented Room v2 schema (`PlaylistEntity`, `PlaylistTrackCrossRef`, indexed `FavoriteEntity`, `MIGRATION_1_2` + `2.json` schema), `PlaylistDao` / `RoomPlaylistRepository`, Playlists tab + Favorites smart playlist + `PlaylistDetailScreen` / `FavoritesDetailScreen` + Android Auto Playlists browse tree, `FisherYatesShuffleEngine` + `QueueStateMachine` (Play Next, Add to Queue, drag-and-drop queue reorder, deterministic Repeat Off/One/All), and Jetpack Proto DataStore (`playback_resumption.proto` + `DataStorePlaybackResumptionStore` + async cold-start `PlaybackService` restore). Verified `ktlintCheck`, `detekt`, `lintDebug`, 70/70 JVM tests, `installDebug` + launch on `SM-A528B`, and 12/12 non-call instrumented tests on `SM-A528B` API 34 (`audioFocusTransientResumesAndPermanentStaysPaused` blocked only while device telecom call holds audio focus). |
| Phase 6: Equalizer Integration & Audio Effects | `1269–1278` | In Progress | 95% | Needs API 26 & manual EQ check | Implemented `ServiceAudioEffectsController` + `AudioEffectsSessionBinder` + `AndroidAudioEffectsBackend` (`Equalizer`, `BassBoost`, `Virtualizer`, `LoudnessEnhancer`) bound to `PlaybackService` `onAudioSessionIdChanged` & `AudioDeviceCallback` with offload coordination, dynamic 5/10-band `EqualizerScreen` + response curve + auxiliary effect controls/bypass switches, and Proto DataStore (`audio_effects.proto` / `DataStoreAudioEffectsStore`) presets + `ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL` delegation. Verified `ktlintCheck`, `detekt`, `lintDebug`, 84/84 JVM/Robolectric tests, and `installDebug` + launch on `SM-A528B` API 34. |
| Phase 7: Synchronized Lyrics & Ecosystem Features | `1279–1288` | In Progress | 50% | Depends on Phases 2–3 | Stories 7.1–7.2 complete. Added interactive karaoke lyrics to Now Playing with active-line auto-scroll, active-word progress sweep, user-scroll pause/resume, timestamp seeking, local LRC import, optional LRCLIB search, and cache clearing. Verified `ktlintCheck`, `detekt`, `lintDebug`, 96/96 unit tests, and `installDebug` + launch on `SM-A528B` API 34. |
| Phase 8: Performance Optimization, Edge Cases & Testing | `1289–1294` | Pending | 0% | Depends on Phases 1–7 | Not started; no Coil cache tuning, Macrobenchmark/Baseline Profile, or full edge-case test pass yet. |

## Phase Checklists

### Phase 1: Music Scanning and Library Engine (`511–700`)
- [x] **1.1** Permission Handling & Storage Access (`READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE`)
- [x] **1.2** MediaStore Query Pipeline (`ContentObserver`, `Flow`, duration/MIME filtering)
- [x] **1.3** Room Persistence Layer (`TrackEntity`, `AlbumEntity`, `ArtistEntity`, `FavoriteEntity`, incremental sync)
- **Verification:** `ktlintCheck`, `detekt`, `lintDebug` (0 errors, no baseline), `testDebugUnitTest` (10/10 passed), `connectedDebugAndroidTest` on `SM-A528B` API 34 (5/5 passed), and live debug install/launch/MediaStore scan (247 tracks) verified on `SM-A528B` API 34. Pending: API 26 emulator/device manual check and `adb push` live `ContentObserver` verification.

### Phase 2: Media3 ExoPlayer & Playback Architecture (`701–878`)
- [x] **2.1** ExoPlayer Instance Configuration & Audio Attributes
- [x] **2.2** Playback Controller & State Unification Architecture (`PlayerController` / `StateFlow`)
- [x] **2.3** Transport & Audio Focus Management
- **Verification:** `ktlintCheck`, `detekt`, `lintDebug` (0 errors), `testDebugUnitTest` (31/31 passed), and `connectedDebugAndroidTest` on `SM-A528B` API 34 (9/9 passed, including 5s WAV play/seek/complete, unknown `mediaId` drop, corrupt MP3 auto-skip, and transient/permanent audio focus). Pending: API 26 emulator/device verification.

### Phase 3: Modern UI with Material 3 Expressive Design (`879–1078`)
- [x] **3.1** Now Playing Sheet, `AnchoredDraggable` Architecture & Motion Constraints
- [x] **3.2** Material 3 Expressive Spring Physics & Vector Icon Morphing
- [x] **3.3** Custom Canvas Audio Waveform Visualizer & FFT Math Render Engine
- [x] **3.4** Asynchronous Palette Extraction & WCAG Contrast Pipeline
- [x] **3.5** Navigation Architecture & Recomposition-Optimized Lazy Grids
- [x] **3.6** Dynamic Album-Art Theme Engine
- **Verification:** `ktlintCheck`, `detekt`, `lintDebug` (0 errors), `testDebugUnitTest` (43/43 passed, including 20-seed WCAG contrast checks, Palette seed extraction, `ThemeViewModel`, `NowPlayingViewModel`, `SettingsViewModel`, `FftEngine`/`PcmSpectrumBridge`, and Robolectric Compose UI tests for `LibraryScreen` & `NowPlayingSheet`), and `connectedDebugAndroidTest` on `SM-A528B` API 34 (9/9 passed). Pending: API 26 emulator/device manual check.

### Phase 4: Background Playback, Notifications & System MediaSession (`1079–1260`)
- [x] **4.1** Architecture & Service Lifecycle Management
- [x] **4.2** `MediaSession.Callback` Delegation & Command Interception
- [x] **4.3** System Media Notification Provider
- [x] **4.4** Android Auto & Wear OS External System Connectivity
- **Verification:** `ktlintCheck`, `detekt`, `lintDebug` (0 errors), `testDebugUnitTest` (58/58 passed), `connectedDebugAndroidTest` on `SM-A528B` API 34 (11/11 passed), and live debug installs/launch on `SM-A528B`. Pending: API 26, Pixel/Xiaomi, Bluetooth headset, Android Auto DHU, and paired watch manual matrix checks (see [docs/device-test-matrix.md](./docs/device-test-matrix.md)).

### Phase 5: Playlists, Favorites, Shuffle & Queue Logic (`1261–1268`)
- [x] **5.1** Relational Database Playlist Schema & DAO Layer
- [x] **5.2** Shuffle Engine & Dynamic Queue State Machine
- [x] **5.3** State Resumption Engine via Jetpack DataStore
- **Verification:** `ktlintCheck`, `detekt`, `lintDebug` (0 errors), `testDebugUnitTest` (70/70 passed), `installDebug` + launch on `SM-A528B` API 34, and `connectedDebugAndroidTest` on `SM-A528B` API 34 (12/12 excluding `audioFocusTransientResumesAndPermanentStaysPaused` while device call holds `AudioFocus_For_Phone_Ring_And_Calls`, including Room `MIGRATION_1_2` and `PlaylistDao` CRUD/reorder/rescan survival tests). Pending: API 26 emulator/device manual check.

### Phase 6: Equalizer Integration & Audio Effects (`1269–1278`)
- [x] **6.1** `AudioSessionId` Mapping & DSP Engine Setup
- [x] **6.2** Multi-Band Interactive Equalizer UI & Real-Time Gain Controls
- [x] **6.3** Audio Effect Processing Pipeline (Bass Boost, Virtualizer & Loudness Enhancer)
- [x] **6.4** Preset Management, Persistence & System Equalizer Delegation
- **Verification:** `ktlintCheck`, `detekt`, `lintDebug` (0 errors), `testDebugUnitTest` (84/84 passed, including `ServiceAudioEffectsControllerTest`, `DataStoreAudioEffectsStoreTest`, `EqualizerViewModelTest`, and `EqualizerScreenUiTest`), and `installDebug` + launch on `SM-A528B` API 34. Pending: API 26 check and manual live DSP/EQ listening check.

### Phase 7: Synchronized Lyrics & Ecosystem Features (`1279–1288`)
- [x] **7.1** Multi-Format LRC Lyric Parser Engine & Embedded Tag Extractor
- [x] **7.2** Interactive Karaoke-Style Auto-Scroll Lyric UI
- [ ] **7.3** Chromecast & Remote Media Receiver Integration
- [ ] **7.4** Home Screen Widgets & Live Lock-Screen Cards
- **Verification:** Stories 7.1–7.2 verified with `ktlintCheck`, `detekt`, `lintDebug` (0 errors), 96/96 JVM unit tests, and `installDebug` + launch on `SM-A528B` API 34.

### Phase 8: Performance Optimization, Edge Cases & Testing (`1289–1294`)
- [ ] **8.1** Memory & Image Cache Tuning
- [ ] **8.2** Edge Cases & Comprehensive Testing
- **Verification:** Not run

## Session Log
- **2026-12-13:** Initialized [Gemini.md](./Gemini.md) with verified line ranges for `docs/plan.md` (1,264 lines) and created root `PROGRESS.md` with all 8 phases set to `Pending` (0%). No application code or Gradle project files exist yet.
- **2026-12-13:** Completed Phase 1 implementation and dev setup for **Soul Play** on branch `feature/phase1-library-engine`: Gradle version catalog + AGP 9.2.1 + Hilt + Room (`exportSchema = true` + `FavoriteEntity`) + Coil 3 `ArtworkLoader` + DataStore + `MediaStoreScanner` + `MediaStoreObserver` + `PermissionGate` + temporary Songs/Albums/Artists Compose screen. Verified on JVM unit tests (10/10), Room/scanner instrumented tests (5/5), lint/ktlint/detekt, and live Samsung `SM-A528B` (Android 14 / API 34) install & cold launch; API 26 manual check remains pending.
- **2026-12-13:** Completed Phase 2 Media3 ExoPlayer & Playback Architecture (`PlaybackService`, `ExoPlayerFactory`, `PlaybackSessionCallback`, `PlaybackErrorSkipPolicy`, `MediaControllerPlayerController`, DataStore `audioOffloadEnabled`, and `LibraryScreen` tap-to-play + mini transport bar + snackbar). Verified `ktlintCheck`, `detekt`, `lintDebug`, 31/31 JVM unit tests, and 9/9 instrumented tests on `SM-A528B` (API 34); merged into `main` and ready for Phase 3.
- **2026-12-13:** Completed Phase 3 Modern UI with Material 3 Expressive Design on branch `feature/phase3-m3-expressive-ui` (commits `c429ecf`..HEAD): dynamic album-art `ColorScheme` engine (`SeedColorExtractor`, `ColorSchemeFactory`, `ThemeViewModel`, `SoulPlayTheme`/`NowPlayingTheme`), type-safe Navigation Compose + `WindowSizeClass` adaptive tabs/rail + `LazyVerticalGrid` albums + detail/settings screens, `AnchoredDraggable` `NowPlayingSheet` + `MorphingArtwork` + queue panel, bouncy spring physics + `AnimatedVectorDrawable` play/pause morphing, 64-band FFT `AudioWaveformVisualizer` via `TeeAudioProcessor` (`PcmSpectrumBridge`), and ADR 0002. Verified `ktlintCheck`, `detekt`, `lintDebug`, 43/43 JVM/Compose UI tests, and 9/9 instrumented tests on `SM-A528B` (API 34).
- **2026-12-13:** Completed Phase 4 Background Playback, Notifications & System MediaSession on branch `feature/phase4-background-playback`: `PlaybackService` migrated to `MediaLibraryService` with `PlaybackServiceLifecyclePolicy`, `MediaSessionService.Listener` restriction notice, `POST_NOTIFICATIONS` first-playback prompt + Settings links, `onConnect` trust validation + `ACTION_TOGGLE_FAVORITE`, `DataStorePlaybackResumptionStore` + `onPlaybackResumption`, `DefaultMediaNotificationProvider` + `ic_stat_music` + Now Playing tap launch, `AppBitmapLoader` reusing `AlbumArtBitmapLoader`, and `MediaLibraryBrowser` + `automotive_app_desc.xml`. Verified `ktlintCheck`, `detekt`, `lintDebug`, 58/58 JVM tests, 11/11 instrumented tests on `SM-A528B` API 34, and `docs/device-test-matrix.md`.
- **2026-12-13:** Completed Phase 5 Playlists, Favorites, Shuffle & Queue Logic on branch `feature/phase5-playlists-queue`: Room v2 `PlaylistEntity` & `PlaylistTrackCrossRef` + `MIGRATION_1_2`, indexed `FavoriteEntity` + `observeFavorites()`, Playlists tab + `FavoritesDetailScreen` + `PlaylistDetailScreen` + `TrackOptionsSheet`/`AddToPlaylistSheet` + Android Auto playlists tree, `FisherYatesShuffleEngine` + `QueueStateMachine` + drag-and-drop `QueuePanel`, and Jetpack Proto DataStore (`playback_resumption.proto`) with legacy migration and async cold-start `PlaybackService` restore. Verified `ktlintCheck`, `detekt`, `lintDebug`, 70/70 JVM tests, `installDebug` + launch on `SM-A528B`, and 12/12 non-call instrumented tests on `SM-A528B` API 34.
- **2026-12-13:** Implemented Phase 6 Equalizer Integration & Audio Effects (Stories 6.1–6.4) on branch `feature/phase6-equalizer-effects` (pushed per story): `ServiceAudioEffectsController` + `AndroidAudioEffectsBackend` (`Equalizer`, `BassBoost`, `Virtualizer`, `LoudnessEnhancer`) bound to `PlaybackService` `audioSessionId` & `AudioDeviceCallback`, multi-band `EqualizerScreen` wired from `NowPlayingSheet` and `SettingsScreen`, auxiliary effect sliders/bypass switches, and Proto DataStore (`audio_effects.proto`) presets + `ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL` delegation. Verified `ktlintCheck`, `detekt`, `lintDebug`, 84/84 JVM/Robolectric tests, and `installDebug` + launch on `SM-A528B` API 34.
- **2026-12-13:** Implemented Story 7.1 (Multi-Format LRC Parser & Embedded Tag Extractor) on `feature/phase7-lyrics-ecosystem`: `TrackLyrics` binary-searchable model, `LrcParser` (multi-timestamp, `[offset:]`, enhanced word-level `<mm:ss.xx>`), `EmbeddedLyricsExtractor` (`SYLT`/`USLT`/FLAC/MP4), `SidecarLyricsReader`, Room v3 `TrackLyricsEntity` + `MIGRATION_2_3`, optional `LrclibLyricsClient` + `LyricsPreferencesRepository` Settings toggle. Verified `ktlintCheck`, `detekt`, `lintDebug`, 92/92 unit tests, and `installDebug` + launch on `SM-A528B`.
- **2026-12-13:** Implemented Story 7.2 (Interactive Karaoke Lyrics UI) on `feature/phase7-lyrics-ecosystem`: responsive lyrics panel in the Now Playing sheet, active-line auto-scroll, karaoke word progress, tap-to-seek, manual scroll pause with resume control, local LRC import, optional LRCLIB lookup, and cached lyric clearing. Verified `ktlintCheck`, `detekt`, `lintDebug`, 96/96 JVM/Robolectric tests, and `installDebug` + launch on `SM-A528B` API 34.
