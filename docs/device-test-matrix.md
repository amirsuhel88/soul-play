# Phase 4–9 Device & Verification Matrix

Recorded for `feature/phase9-playback-library-enhancements` (Phase 9 verification on `SM-A528B`; release checks also ran for `v1.0.0` on `main`).

## Automated Verification

| Suite | Target | Result | Coverage Notes |
| --- | --- | --- | --- |
| `ktlintCheck` | JVM | Passed | 0 style violations across `main`, `test`, `androidTest`, and Gradle scripts |
| `detekt` | JVM | Passed | 0 static analysis issues |
| `lintDebug` | Android | Passed | 0 errors (`warningsAsErrors = true`, including Android Auto manifest/search checks) |
| `testDebugUnitTest` | JVM + Robolectric (SDK 34) | 118/118 passed | Covers Phases 1–9 across 34 suites (`TransitionFadeEngineTest`, `MediaControllerPlayerControllerTest`, `NowPlayingViewModelTest`, `SettingsViewModelTest`, `AudioCursorMapperTest`, `RoomDaosTest`, `MediaLibraryBrowserTest`, `AlbumArtCachingTest`, etc.) |
| `connectedDebugAndroidTest` | Samsung `SM-A528B` (Android 14 / API 34) | 15/15 passed | `AppDatabaseTest` (7/7, including `MIGRATION_3_4`), `MediaStoreScannerTest` (2/2), and `PlaybackServiceTest` (6/6: corrupt auto-skip, transient/permanent audio focus resume/pause, unknown `mediaId` drop, foreground service play/pause, WAV seek/complete, and `MediaBrowser` 6-folder root/custom-command/favorite IPC). |

## Device Matrix

| Device / Environment | OS / API | Status | Verified Behavior / Pending Notes |
| --- | --- | --- | --- |
| Samsung Galaxy A52s (`SM-A528B`) | Android 14 (API 34) | Verified (automated + scroll profiling + release) | `connectedDebugAndroidTest` 15/15 passed; debug cold launch `1582 ms` on Phase 9 build. Earlier `v1.0.0` baseline verified signed release APK/AAB and 10-fling library-scroll `gfxinfo`: cold cache `301` frames (`7` janky / `2.33%`, p50 `7 ms`, p90 `10 ms`, p95 `11 ms`, p99 `19 ms`, Java Heap `26,892 KiB`, PSS `206,180 KiB`); warm cache `310` frames (`5` janky / `1.61%`, p50 `7 ms`, p90/p95/p99 `10 ms`, Java Heap `17,700 KiB`, PSS `198,438 KiB`, `coil_artwork_cache` `412 KiB`). |
| Android API 26 Device / Emulator | Android 8.0 (API 26) | Pending | No local API 26 emulator or system image installed (`/home` has `4.5 GiB` free, insufficient to safely install a system image + AVD). |
| Pixel / Xiaomi Devices | Android 14–15 | Pending | Cross-OEM lock-screen / quick-settings media rendering check not run locally. |
| Android Auto DHU | Desktop Head Unit | Pending | `MediaLibraryService` + `automotive_app_desc.xml` + `MEDIA_PLAY_FROM_SEARCH` + `MediaBrowser` IPC verified; live DHU visual pass pending. |
| Wear OS Watch | Paired Watch | Pending | Relies on system notification/MediaSession mirroring; paired watch hardware not connected locally. |
