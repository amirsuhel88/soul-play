# ADR 0001: Phase 1 Toolchain, Schema, and StrictMode Deviations

- **Status:** Accepted
- **Date:** 2026-12-13
- **Scope:** Phase 1 setup and library engine (`docs/plan.md` Chapter 1 & Phase 1)

## Context
1. Local tooling uses Gradle `9.4.1`, AGP `9.2.1` (which enables built-in Kotlin `2.3.10` and removes the legacy `org.jetbrains.kotlin.android` and `kapt` plugins), and `androidx.compose:compose-bom:2026.08.00` whose AAR metadata requires `compileSdk = 37`.
2. `P1-C` showed `isFavorite` on `TrackEntity` while recommending a separate `favorites` table joined at query time.
3. Testing on Samsung `SM-A528B` (Android 14 / OneUI) revealed that `android.app.IdsController.openIdsWindow` reads SharedPreferences on the main thread during `ActivityThread.handleResumeActivity`, causing `StrictMode.ThreadPolicy.penaltyDeath()` to crash before app UI renders.
4. `MediaStore.VOLUME_EXTERNAL` / `MediaStore.Audio.Media.getContentUri(...)` and `MediaMetadataRetriever.close()` require API 29, whereas `minSdk = 26`.

## Decisions
1. **Build & SDK:** Use AGP `9.2.1` with built-in Kotlin `2.3.10`, KSP `2.3.6`, Hilt `2.60.1`, Room `2.8.5`, Compose BOM `2026.08.00`, Coil `3.4.0`, DataStore `1.1.7`, ktlint `15.0.1`, Detekt `2.0.0-alpha.7`, `compileSdk = 37`, `targetSdk = 37`, `minSdk = 26`, and `@param:` targets on Hilt constructor qualifiers for `-Werror`.
2. **Favorites Table:** Omit `isFavorite` from `TrackEntity`; store user favorites in `FavoriteEntity(trackId PRIMARY KEY, addedAtEpochMs)` joined via `TrackWithFavorite`.
3. **API 26–28 Guards:** Guard `MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)` with `EXTERNAL_CONTENT_URI` below API 29, and call `MediaMetadataRetriever.release()` in `finally`.
4. **StrictMode:** Keep `detectAll().penaltyLog()` in debug, and on API 28+ use `penaltyListener` to crash only when a stack frame belongs to `com.amir.musicplayer`, while keeping `penaltyDeath()` on API 26–27.
5. **DEX Test Names:** Keep backtick sentence test names in JVM `test/` sources and use camelCase test names in `androidTest/` because DEX `< 040` (`minSdk = 26`) forbids spaces in method names.
