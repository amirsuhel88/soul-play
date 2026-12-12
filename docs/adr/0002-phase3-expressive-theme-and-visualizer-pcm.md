# ADR 0002: Phase 3 Material 3 Expressive API, PCM Visualizer Feed, and UI Verification

- **Status:** Accepted
- **Date:** 2026-12-13
- **Scope:** Phase 3 Modern UI with Material 3 Expressive Design (`docs/plan.md` lines `879–1078`)

## Context
1. `docs/plan.md` Phase 3 references `MaterialExpressiveTheme` / `MotionScheme.expressive()` (`T-D`), `AnchoredDraggableState` (`U-C`), 64-band FFT audio visualizer data (`3.3`), and red/green/blue Now Playing screenshot checks (`T-G`).
2. Under the pinned `composeBom = "2026.08.00"` (`androidx.compose.material3:material3:1.4.0`), `MaterialExpressiveTheme`, `MotionScheme`, and `ExperimentalMaterial3ExpressiveApi` are `internal` to the library.
3. Android's `android.media.audiofx.Visualizer` requires the dangerous `RECORD_AUDIO` permission and fails when hardware audio offload is enabled (enabled by default in Phase 2).
4. Adding Roborazzi/Paparazzi Gradle plugins introduces extra plugin/toolchain surface alongside AGP `9.2.1` built-in Kotlin `2.3.10`, whereas Robolectric `4.18.1` + Compose UI test rules are already integrated.

## Decisions
1. **Expressive Theme Wrapper:** Keep `composeBom = "2026.08.00"` per ADR 0001 and isolate `MaterialTheme` inside `ExpressiveThemeWrapper.kt` paired with explicit expressive springs (`Spring.DampingRatioLowBouncy`, `Spring.StiffnessMediumLow`).
2. **AnchoredDraggable Foundation API:** Isolate Foundation `1.12` `AnchoredDraggableDefaults.flingBehavior(...)` + `NestedScrollConnection` inside `NowPlayingSheetMotion.kt`.
3. **Privacy-Safe Visualizer Data:** Avoid `RECORD_AUDIO`. Hook ExoPlayer's `TeeAudioProcessor` inside `ExoPlayerFactory` to feed 16-bit PCM buffers into lock-free `PcmSpectrumBridge` + 64-band `FftEngine` when offload is off, and fall back to a smooth track-seeded harmonic waveform when hardware offload is active.
4. **UI & Dynamic Theme Verification:** Verify `NowPlayingSheet`, `LibraryScreen`, and dynamic red/green/blue cover color transitions using `androidx.compose.ui.test.junit4.v2.createComposeRule` on Robolectric alongside `ColorSchemeFactoryTest` (20 seeds), `SeedColorExtractorTest`, `ThemeViewModelTest`, and `FftEngineTest`.
