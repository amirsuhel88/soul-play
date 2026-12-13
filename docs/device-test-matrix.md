# Phase 4–8 Device & Verification Matrix

Recorded for `main` (`v1.0.0`, including Phase 8 verification on `SM-A528B`).

## Automated Verification

| Suite | Target | Result | Coverage Notes |
| --- | --- | --- | --- |
| `ktlintCheck` | JVM | Passed | 0 style violations across `main`, `test`, `androidTest`, and Gradle scripts |
| `detekt` | JVM | Passed | 0 static analysis issues |
| `lintDebug` / `lintRelease` | Android | Passed | 0 errors (`warningsAsErrors = true`, including Android Auto manifest/search checks) |
| `testDebugUnitTest` | JVM + Robolectric (SDK 34) | 110/110 passed | Covers Phases 1–8 across 33 suites (`AlbumArtCachingTest`, `RoomDaosTest`, `ExoPlayerFactoryTest`, `QueueStateMachineTest`, `PlaybackErrorSkipPolicyTest`, `LrcParserTest`, `EmbeddedLyricsExtractorTest`, `AudioCursorMapperTest`, etc.) |
| `connectedDebugAndroidTest` | Samsung `SM-A528B` (Android 14 / API 34) | 13/14 passed (1 blocked by active call) | `AppDatabaseTest` (6/6), `MediaStoreScannerTest` (2/2), and 5/6 `PlaybackServiceTest` (`corruptTrackSkipsAutomaticallyToValidNextTrack`, `unknownMediaIdIsSilentlyIgnored`, `activePlaybackRunsServiceInForegroundAndStopsWhenPaused`, `playSampleSeekAndComplete`, and `mediaBrowserNavigatesRootAndSongsAndRejectsUnknownCommand` after `STATE_READY` sync fix). `audioFocusTransientResumesAndPermanentStaysPaused` blocked while `com.android.server.telecom` holds `AudioFocus_For_Phone_Ring_And_Calls` (`LOCK`). |

## Device Matrix

| Device / Environment | OS / API | Status | Verified Behavior / Pending Notes |
| --- | --- | --- | --- |
| Samsung Galaxy A52s (`SM-A528B`) | Android 14 (API 34) | Verified (automated + install/launch) | Signed `v1.0.0` built/verified; debug APK installed (`coil_artwork_cache` populated at `928 KiB`, hot-launch `161 ms`, PSS `167,141 KiB`). Scroll `gfxinfo` comparison deferred because active call (`SingleCallActivity`) is in foreground. |
| Android API 26 Device / Emulator | Android 8.0 (API 26) | Pending | No local API 26 emulator or system image installed (`/home` has `4.5 GiB` free, insufficient to safely install a system image + AVD). |
| Pixel / Xiaomi Devices | Android 14–15 | Pending | Cross-OEM lock-screen / quick-settings media rendering check not run locally. |
| Android Auto DHU | Desktop Head Unit | Pending | `MediaLibraryService` + `automotive_app_desc.xml` + `MEDIA_PLAY_FROM_SEARCH` + `MediaBrowser` IPC verified; live DHU visual pass pending. |
| Wear OS Watch | Paired Watch | Pending | Relies on system notification/MediaSession mirroring; paired watch hardware not connected locally. |
