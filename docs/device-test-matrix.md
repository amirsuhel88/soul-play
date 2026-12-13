# Phase 4 Device & Verification Matrix

Recorded for `feature/phase4-background-playback` (`docs/plan.md` lines `1079–1260`).

## Automated Verification

| Suite | Target | Result | Coverage Notes |
| --- | --- | --- | --- |
| `ktlintCheck` | JVM | Passed | 0 style violations across `main`, `test`, `androidTest`, and Gradle scripts |
| `detekt` | JVM | Passed | 0 static analysis issues |
| `lintDebug` | Android | Passed | 0 errors (`warningsAsErrors = true`, including Android Auto manifest/search checks) |
| `testDebugUnitTest` | JVM + Robolectric (SDK 34) | 58/58 passed | Includes `PlaybackServiceLifecyclePolicyTest`, `PlaybackSessionCallbackTest` (trusted/untrusted `onConnect`, `TOGGLE_FAVORITE`, `onPlaybackResumption`, voice search, `onGetChildren`/`onGetSearchResult`), `AppBitmapLoaderTest`, `MediaLibraryBrowserTest` |
| `connectedDebugAndroidTest` | Samsung `SM-A528B` (Android 14 / API 34) | 11/11 passed | Includes `PlaybackServiceTest` (foreground service active playback, `MediaBrowser` root/folders IPC, custom command rejection & `TOGGLE_FAVORITE`, audio focus, error skip, WAV seek/complete), `AppDatabaseTest`, `MediaStoreScannerTest` |

## Device Matrix

| Device / Environment | OS / API | Status | Verified Behavior / Pending Notes |
| --- | --- | --- | --- |
| Samsung Galaxy A52s (`SM-A528B`) | Android 14 (API 34) | Verified (automated + install/launch) | Debug APK installed after each Phase 4 story; `connectedDebugAndroidTest` 11/11 passed; foreground service notification + `MediaBrowser` IPC verified. Manual Bluetooth headset, lock-screen visual inspection, and swipe-away while playing/paused remain for interactive QA. |
| Android API 26 Device / Emulator | Android 8.0 (API 26) | Pending | No local API 26 emulator/device available in this environment. |
| Pixel / Xiaomi Devices | Android 14–15 | Pending | Cross-OEM lock-screen / quick-settings media rendering check not run locally. |
| Android Auto DHU | Desktop Head Unit | Pending | `MediaLibraryService` + `automotive_app_desc.xml` + `MEDIA_PLAY_FROM_SEARCH` + `MediaBrowser` IPC verified; live DHU visual pass pending. |
| Wear OS Watch | Paired Watch | Pending | Relies on system notification/MediaSession mirroring; paired watch hardware not connected locally. |
