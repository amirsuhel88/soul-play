**Android Music Player Master Index**

Project Lead: Amir Suhel Target Stack: Kotlin • Jetpack Compose • Material 3 Expressive • Media3 ExoPlayer

**0. Engineering Standards & Best Practices (Read This First)**

**Purpose:** these rules apply to every phase in this document. Any developer or coding agent implementing a phase must follow them without asking. When a phase instruction and a rule here seem to conflict, the phase instruction wins for that specific item and the exception should be noted in the commit message.

**0.1 Core Design Principles**

- **Single Responsibility:** one class, one reason to change. A ViewModel holds UI state and handles UI events; it does not parse files, run SQL or build notifications.

- **Open/Closed:** extend behaviour by adding a new implementation or use-case, not by adding more if/else branches to an existing class.

- **Liskov** **and Interface Segregation:** small interfaces (LibraryRepository, PlaylistRepository, PlayerController) instead of one large "Manager". Fakes used in tests must be substitutable for the real class.

- **Dependency Inversion:** higher layers depend on interfaces defined in the domain layer; implementations are bound with Hilt. Never construct a dependency with its constructor inside business logic.

- **DRY, but only for real duplication:** extract on the third repetition, and only when the copies change for the same reason. Wrong abstraction is worse than duplication.

- **KISS and YAGNI:** build what the current phase needs. No speculative extension points, no generic "BaseXyz" classes without two real users.

- **Separation of concerns:** UI, domain and data code never mix. A composable never calls Room, MediaStore or ExoPlayer; a repository never imports androidx.compose.

- **Single source of truth and unidirectional data flow:** state flows down (ViewModel to UI), events flow up (UI to ViewModel). Each piece of state has exactly one owner.

- **Fail fast at boundaries, be forgiving inside:** validate inputs from MediaStore, files, network and user intents at the edge; after that, use non-null, validated types.

- **Make illegal states unrepresentable:** model state with sealed interfaces and data classes instead of nullable fields plus boolean flags (see 0.4).

**0.2 Kotlin Language Rules**

- **Follow the official Kotlin coding conventions** and the Android Kotlin style guide: 4-space indent, 100-120 column limit, no wildcard imports, one top-level class per file (small related sealed hierarchies may share a file).

- **Immutability first:** val over var, data classes with val properties, read-only List/Map/Set in public APIs (never expose MutableList or MutableStateFlow). Mutate by copy().

- **Null safety:** avoid !! entirely (allowed only in tests). Use ?., ?:, let, requireNotNull / checkNotNull with a message, and sealed types for "absent" states. Do not use lateinit for anything that can be constructor-injected.

- **Expression bodies and scope functions with restraint:** use apply for configuration blocks, let for null handling, also for side effects. Do not nest scope functions more than one level.

- **Prefer sealed interface plus when:** make when exhaustive (no else branch) so the compiler flags new cases.

- **Value classes and** **typealiases:** wrap primitive IDs (@JvmInline value class TrackId(val value: Long)) once a function takes two or more Long parameters, to prevent mixing album and track IDs.

- **Extension functions** for mapping and small utilities, kept in a file named after the target (TrackMappers.kt). Do not hide business logic in extensions.

- **Constants:** const val in an object or top-level file; no magic numbers (name every duration, size and threshold, e.g. MIN_TRACK_DURATION_MS).

- **Visibility:** default to private or internal. Only the interface and the models used across layers are public.

- **Properties over getters/setters; named arguments** for calls with more than two parameters or any Boolean parameter.

- **Avoid Java-style patterns:** no static utility classes, no builders when named/default arguments work, no checked-exception style error handling.

- **Opt-in annotations:** any use of @UnstableApi (Media3), @ExperimentalMaterial3ExpressiveApi or similar is isolated in one wrapper file with a comment explaining why, so upgrades touch one place.

**0.3 Naming Conventions**

- Packages: all lowercase, no underscores (com.amir.musicplayer.data.local.db).

- Classes and interfaces: PascalCase nouns; implementations are named by what they do (RoomLibraryRepository), not with an Impl suffix unless there is only one obvious implementation.

- Functions: camelCase verbs; Boolean properties start with is/has/can/should; Flow-returning functions are named observeXxx(), suspend one-shot functions are named getXxx()/loadXxx().

- Composables: PascalCase nouns (NowPlayingSheet), state-hoisted parameters first, modifier as the first optional parameter, content lambdas last.

- Test names describe behaviour in a sentence: `deleteNotSeen removes tracks missing from the latest scan` (backticks allowed in test source sets only).

- Resources: snake_case with a type prefix (ic_play_24, string names grouped by screen: nowplaying_title).

**0.4 State Modelling and Error Handling**

`// UI state: one sealed type per screen, never several nullable fields + flags` ` sealed interface  ``LibraryUiState``  { ` `   data object Loading :  ``LibraryUiState` `  data class Content(``val``  tracks: List< ``TrackUiModel`` >,  ``val``   ``isScanning`` : Boolean) :  ``LibraryUiState` `  data class Empty(``val``  reason:  ``EmptyReason`` ) :  ``LibraryUiState` `   data class Error(@StringRes  ``val``  message: Int,  ``val``  retry: Boolean) :  ``LibraryUiState` `}`  `// Domain results: typed outcome instead of throwing across layers` `sealed interface Outcome<out T> {` `  data class Success<T>(``val``  value: T) : Outcome<T> ` `  data class Failure(``val``  error:  ``AppError``) : Outcome<Nothing>` `}` ` sealed interface  ``AppError``  { ` `   data object  ``PermissionDenied``  :  ``AppError` `   data object  ``FileMissing``  :  ``AppError` `  data class Unknown(``val``  cause: Throwable) :  ``AppError` `}`

- Catch exceptions at the data boundary, convert to AppError, and map to a user-facing string only in the UI layer. Never show exception.message to the user.

- Never swallow exceptions silently. At minimum log with Timber (debug builds) and report non-fatal errors to the crash reporter if one is added.

- Never catch CancellationException without rethrowing it; do not wrap suspend calls in a blanket runCatching inside coroutines unless you rethrow cancellation.

- Use require/check/error for programmer errors (violated preconditions), not for expected runtime failures like a missing file.

**0.5 Coroutines and Flow Rules**

- **Structured concurrency only:** launch from viewModelScope, lifecycleScope, a service scope, or an injected application scope with SupervisorJob. No GlobalScope, no runBlocking outside tests.

- **Inject dispatchers** (IoDispatcher, DefaultDispatcher, MainDispatcher); never hard-code Dispatchers.IO inside a class. Switch dispatcher with withContext at the data layer so callers never care.

- **Suspend functions are main-safe:** a suspend function must be safe to call from the main thread; it moves itself to the right dispatcher.

- **Expose Flow, collect lifecycle-aware:** in Compose use collectAsStateWithLifecycle(); in ViewModels convert cold Flows to StateFlow with stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial).

- **StateFlow** **for state,** **SharedFlow/Channel for one-off events** (navigation, snackbars). Do not use StateFlow for events; they get lost or replayed.

- **Cancellation and timeouts:** use mapLatest / collectLatest for work that must be cancelled on new input; use withTimeout for I/O that may hang (cloud lookups, lyrics fetch).

- **No blocking calls on the main thread:** StrictMode is enabled in debug builds (detectAll, penaltyLog and penaltyDeath for disk reads on main) so violations fail early.

- **Avoid shared mutable state:** if unavoidable, confine it to one coroutine, use a Mutex, or an atomic type. Do not use synchronized blocks with suspend calls inside.

**0.6 Jetpack Compose Rules**

- **State hoisting:** stateless composables receive state and lambdas; a screen-level composable connects them to a ViewModel. Every reusable composable has a @Preview.

- **Stable parameters:** pass immutable models (@Immutable / @Stable data classes, kotlinx.collections.immutable lists or a wrapper) to avoid unnecessary recomposition. Check with the Compose compiler reports when performance work starts.

- **Keys:** always provide key = { it.id } in LazyColumn/LazyGrid items and contentType when item types differ.

- **Read state late:** defer reads into lambdas (Modifier.offset { }, graphicsLayer { }, drawBehind { }) for values that change every frame (drag offset, position ticks) so only the draw or layout phase reruns.

- **Side effects:** LaunchedEffect for suspend work keyed on real inputs, DisposableEffect for register/unregister, rememberUpdatedState for callbacks captured by long-lived effects. Never start work in the composable body.

- **Modifiers:** accept a Modifier parameter on every public composable, apply it to the root element once, and keep it first among optional parameters.

- **Theming:** read colours, typography and shapes only from MaterialTheme; no hard-coded Color(0xFF...) in screens (the album-art theme depends on this).

- **Accessibility:** contentDescription on every non-decorative icon and image, minimum 48dp touch targets, semantics for custom controls (play/pause toggle, seek bar), and test with TalkBack and font scale 200%.

- **Navigation:** single Activity with Navigation Compose; routes are typed (serializable route classes) and arguments are IDs only, never whole objects.

- **Previews and screenshot tests** for each screen in light, dark, large font and RTL.

**0.7 Android-Specific Rules**

- **Do not leak Context or Activity:** ViewModels and singletons get only the application Context via @ApplicationContext.

- **Lifecycle:** register/unregister listeners in matching lifecycle callbacks (ContentObserver, Player.Listener, audio effects). Release ExoPlayer, MediaSession and audio effects in the service onDestroy.

- **Permissions:** request in context, explain why, handle permanent denial, never crash when denied.

- **Strings and dimensions in resources** for localisation; no user-visible string literals in code. Support RTL layouts.

- **Background work:** long-running playback uses the media foreground service; deferrable work (re-scan, cache cleanup) uses WorkManager. Never start threads manually.

- **Storage:** content URIs only, no hard-coded paths, no legacy storage permissions beyond what Phase 1 states.

- **ProGuard/R8:** release builds are minified and resource-shrunk from the first release candidate; keep rules live in proguard-rules.pro with a comment per rule.

**0.8 Project Structure, Modules and Packages**

**Rule of thumb:** start as a single :app module with strict package boundaries (as in Section 1.5). Split into Gradle modules only when build time or team size justifies it. The package layout below is already shaped so the split is mechanical later.

`musicplayer``/` ` ├─ app/                         (Application,  ``MainActivity`` ,  ``NavHost``, DI wiring)` `├─ core/` ` │  ├─ common/                   (dispatchers, Outcome,  ``AppError``, extensions, Timber setup)` ` │  ├─  ``designsystem``/             (theme, colours, typography, shared components)` `│  ├─ model/                    (pure Kotlin domain models, no Android imports)` `│  ├─ database/                 (Room: entities, DAOs, migrations, schemas/)` `│  ├─ datastore/                (settings and playback-state stores)` `│  └─ testing/                  (fakes, test rules, test data builders)` ` ├─ data/                        (repositories,  ``MediaStore``  scanner, artwork loader) ` `├─ playback/                    (service, session callback, queue manager, audio effects)` `├─ feature/` ` │  ├─ library/    ``nowplaying``/   playlists/   equalizer/   lyrics/   settings/` ` │  └─ each feature:  ``ui`` / (screens, components),  ``UiState`` ,  ``ViewModel``, navigation route` ` └─ build-logic/                 (convention plugins: android-library, compose, hilt,  ``detekt``)`

- **Package by feature at the top, by layer inside:** feature/library/{ui, state, navigation}; shared layers live in core/ and data/.

- **Dependency direction:** feature -> (domain models, repository interfaces) ; data -> core ; app -> everything. A feature module never depends on another feature module; they communicate through navigation routes and shared repositories.

- **Public API per module:** mark everything internal except the interface, models and DI module. A violation shows up as a compile error, which is the intended safety net.

- **One top-level class per file,** file name equals class name; files containing only extensions or top-level functions are named by topic (TrackMappers.kt, TimeFormat.kt).

- **Convention plugins** in build-logic apply the same compiler options, lint, detekt, Compose and test dependencies to every module, so no module configures them by hand.

- **Version** **catalog** (libs.versions.toml) is the only place to declare dependency versions; no hard-coded versions in build.gradle.kts files.

- **Resource ownership:** strings and icons live in the module that uses them; shared ones live in core:designsystem.

- **Room schemas:** exportSchema = true and the schemas/ folder is committed; every schema change ships with a Migration and a migration test. Never use fallbackToDestructiveMigration in release builds, because user playlists would be lost.

**0.9 Testing Strategy**

**Target mix:** roughly 70% fast unit tests, 20% integration tests (Room, DataStore, ViewModel with fakes), 10% UI and end-to-end tests. Every bug fix starts with a failing test that reproduces it.

- **Unit tests (JVM,** **src/test):** JUnit 5 or JUnit 4 consistently across the project, kotlinx-coroutines-test (runTest, StandardTestDispatcher, MainDispatcherRule), Turbine for Flow assertions, MockK only where a fake is impractical, Truth or AssertJ for readable assertions. Test pure logic: mappers, scan sync decisions, queue manager, shuffle order, LRC parser, colour contrast, repeat-mode state machine.

- **Prefer fakes over mocks:** write FakeLibraryRepository, FakePlayerController, FakeArtworkLoader in core:testing and reuse them. Mocks verify implementation; fakes verify behaviour and survive refactors.

- **Test data builders:** aTrack(id = 1, title = "x") helper functions with sensible defaults so a test states only what matters.

- **Integration tests (src/androidTest** **or** **Robolectric):** Room with an in-memory database, migrations via MigrationTestHelper, DataStore with a temporary file, MediaStore scanner against a fake content provider.

- **ViewModel** **tests:** assert the sequence of UiState values with Turbine, using a TestDispatcher injected through the same qualifiers as production.

- **Compose UI tests:** createComposeRule, find nodes by semantics (test tags only when semantics are not available), assert behaviour (click play, state shows pause) rather than pixels.

- **Screenshot tests:** Paparazzi or Roborazzi for each screen and the Now Playing sheet in light/dark, large font and RTL; the recorded images are reviewed in pull requests.

- **Playback tests:** run on a real device or emulator with short sample audio files in androidTest assets; cover play/pause, seek, next/previous, audio focus loss, headset unplug and service restart.

- **Performance tests:** Macrobenchmark and Baseline Profile generation for cold start and the library scroll, run on a release-like build (see Phase 8).

- **Coverage expectation:** domain and data logic at least 80% line coverage; UI code is covered by behavioural tests, not by a coverage number. Coverage is a signal, not a goal.

- **Test hygiene:** tests are deterministic (no real time, no real network, no random without a fixed seed), independent (any order), and fast (unit suite under 2 minutes).

- **Flaky test policy:** a flaky test is fixed or deleted within one working day; it is never ignored with @Ignore without a ticket reference.

`@Test` `` fun `scan removes tracks that disappeared from  ```MediaStore``` `( ``` ) =  ``runTest``  { ` `  ``val``   ``db``  =  ``inMemoryDb``(``)` `  ``val``  scanner =  ``MediaStoreScanner``(``FakeAudioSource``(``listOf``(``aTrack``(`` 1),  ``aTrack``(`` 2))),  ``db`` ,  ``testDispatcher``)` `  ``scanner.``scan``(``minDurationMs``  = 30_000) ` `  ``scanner.``useSource``(``FakeAudioSource``(``listOf``(``aTrack``(``1))))` `  ``scanner.``scan``(``minDurationMs``  = 30_000) ` `  ``assertThat``(``db.trackDao``(``).``observeAll``(``).first``(``).map``   ``{ it.id``  } ``).``containsExactly``(1L)` `}`

**0.10 Tooling and Automated Quality Gates**

- **Formatting:** ktlint (or Spotless with ktlint) with the official Kotlin style, run on commit and in CI; formatting is never debated in reviews.

- **Static analysis:** detekt with a committed config (complexity, long methods, magic numbers, empty catch blocks, coroutine rules); Android Lint with warningsAsErrors for new code; a baseline file only for legacy findings.

- **Compiler:** allWarningsAsErrors = true for the project; fix or suppress with a comment, never ignore.

- **Compose compiler metrics** reviewed before release to find unstable classes and non-skippable composables.

- **Dependency hygiene:** version catalog, dependency-updates report monthly, no unused dependencies, no dynamic versions (1.+).

- **Build:** Gradle configuration cache and build cache enabled, KSP instead of kapt, non-transitive R classes.

- **CI pipeline on every pull request:** format check, detekt, lint, unit tests, assemble debug; nightly: instrumented tests, screenshot tests, macrobenchmark on a device lab or emulator.

- **Crash and quality signals:** Play Console vitals, optional Firebase Crashlytics, ANR and startup monitoring from the first beta.

**0.11 Git, Branching and Code Review**

- **Branching:** trunk-based with short-lived feature branches (feature/phase2-exoplayer-config), merged by pull request; main is always releasable.

- **Commits:** Conventional Commits (feat, fix, perf, refactor, test, docs, chore, build, ci), imperative mood, subject under 72 characters, body explains why. One logical change per commit, matching the atomic commit roadmaps in each phase.

- **Pull requests:** small (aim under 400 changed lines), with description, screenshots or screen recordings for UI changes, linked issue, and test evidence. A PR that mixes refactoring with behaviour change is split.

- **Review checklist:** correct and tested, follows these standards, no leaked resources, no main-thread blocking, accessibility considered, strings externalised, no secrets or personal data in code or logs.

- **Definition of Done:** code reviewed, CI green, tests added, documentation updated, no new lint or detekt findings, manual check on one low-end and one current device.

- **Never** **commit:** keystores, API keys, local.properties, build outputs, or personal media files used for testing.

**0.12 Documentation and Comments**

- Code explains what; comments explain why. Delete commented-out code (Git remembers it).

- KDoc for every public interface, model and non-obvious function: purpose, parameters that are not self-evident, threading and error behaviour.

- Architecture decisions are recorded as short ADRs in docs/adr/ (context, decision, consequences). This master document is the plan; ADRs capture deviations from it.

- TODO comments carry an owner and a ticket reference (TODO(amir, #12): ...); CI fails on TODOs without one.

- README at the repository root: how to build, run, test, and where the docs live.

**0.13 Security and Privacy**

- The app is offline-first and reads only audio the user already has; it requests no network permission until a feature (lyrics fetch, Cast) needs one.

- No logging of file paths, titles or user library content in release builds.

- Validate every Intent and MediaSession command from outside the app (exported service). Check the caller in onConnect and ignore unknown custom commands.

- Mark components exported only when required (the media service); everything else exported = false. Use PendingIntent.FLAG_IMMUTABLE.

- Backups: exclude databases or caches that should not be restored on another device using backup rules.

- Dependencies come from Google Maven and Maven Central only; review licences (Apache-2.0 / MIT preferred).

**0.14 Performance Rules of Thumb**

- Frame budget: 16.6 ms at 60 Hz, 8.3 ms at 120 Hz. Anything slow moves off the main thread.

- Cold start target: first frame under 1 second on a mid-range device; avoid work in Application.onCreate (initialise lazily or with App Startup).

- Images: always request an explicit size, cache by stable key, never decode full-resolution art for a thumbnail.

- Lists: stable keys, no allocation in item lambdas, derivedStateOf for scroll-dependent state, avoid nested scrolling in the same direction.

- Measure before optimising: Android Studio Profiler, Macrobenchmark, Baseline Profiles. Record the measured improvement in the commit message of any perf( ) change.

**0.15 Pull-Request Checklist (copy into the PR template)**

- Follows the phase instructions in this document and Section 0 standards.

- Unit/integration tests added or updated; all tests pass locally.

- No new warnings from compiler, lint, detekt or ktlint.

- No hard-coded strings, colours or dispatchers.

- Public API minimal; new classes are internal or private by default.

- Lifecycle-safe: everything registered is unregistered, nothing blocks the main thread.

- Accessibility checked (content descriptions, touch targets, TalkBack).

- Screenshots or recording attached for UI changes.

- Migration and migration test added for any Room schema change.

- Documentation, KDoc and ADR updated where behaviour or architecture changed.

**Document Index & Project Structure**

**Section 0: Engineering Standards & Best Practices** (principles, Kotlin rules, coroutines, Compose, packages, testing, tooling, Git, security, performance, PR checklist)

**Section 1: Technology Stack & Core Architecture**

- **1.1** Recommended Technology Stack

- **1.2** Primary Playback Engine (Media3 ExoPlayer, modules)

- **1.3** Build Configuration (Gradle Version Catalog)

- **1.4** Layered Architecture

- **1.5** Package / Module Layout

- **1.6** AndroidManifest Essentials

- **1.7** Dependency Injection with Hilt

- **1.8** Cross-Cutting Conventions

**Section 2: Feature Matrix & Complexity Mapping**

- **2.1** Foundation & UI Features *(Easy)*

- **2.2** System Integration & Background Controls *(Medium)*

- **2.3** Audio Enhancements & Synchronized Features *(Hard)*

**Section 3: Step-by-Step Implementation Roadmap**

- **Phase 1:** Local Media Storage & Scanning Engine

- **Phase 2:** Media3 ExoPlayer & Playback Architecture Integration

- **Phase 3:** Modern UI with Material 3 Expressive Design

- **Phase 4:** Background Playback, Notifications & System MediaSession

- **Phase 5:** Playlists, Favorites, Shuffle & Repeat Queue Logic

- **Phase 6:** Equalizer Integration & Audio Effects

- **Phase 7:** Synchronized Lyrics & Ecosystem Features

- **Phase 8:** Performance Optimization, Edge Cases & Testing

**Section 4: Architectural Decision & Scope Strategy**

- **Option A:** Local Offline Player *(Recommended Path)*

- **Option B:** Cloud Music Streaming Service

**Section 5: Reference Documentation**

**1. Technology Stack & Core Architecture**

**1.1 Recommended Technology Stack**

| **Component** | **Technology / Library** | **Role** |
| --- | --- | --- |
| **Language** | Kotlin | Primary application logic & coroutine handling |
| **UI Framework** | Jetpack Compose | Modern declarative user interface |
| **Design System** | Material 3 Expressive | Motion-rich layout components & dynamic themes |
| **Playback Engine** | Android Media3 ExoPlayer | Audio decoding, buffering, and playback state |
| **Media Service** | MediaSessionService | System interaction, background playback & notifications |
| **Media Discovery** | Android MediaStore API | Local device audio file index queries |
| **Local Database** | Room Database | Storing custom playlists, favorites, and metadata |
| **Preferences** | DataStore | Saving user settings, audio state, and UI modes |
**1.2 Primary Playback Engine**

The foundation relies on **Android Media3** **ExoPlayer**. It eliminates the need for manual audio stream decoding, handling complex media session lifecycle events, notification updates, and background service delegation.

**1.2.1 Why Media3 and not raw** **MediaPlayer** **/** **AudioTrack**

Raw MediaPlayer gives no gapless support, no queue model, no built-in audio focus handling and no MediaSession integration. Raw AudioTrack means writing your own decoders, buffering and clock. Media3 ExoPlayer is an application-level player: it is updated through Gradle (not the OS), supports gapless playback, playlists via setMediaItems(), offloaded audio, and plugs directly into MediaSession. The stable version found at the time of writing is 1.11.1 (a 1.12.0 release candidate also exists). Pin one version for ALL media3 artifacts; mixing versions causes runtime crashes.

**1.2.2 Module responsibilities inside Media3**

- **media3-exoplayer:** the player engine (ExoPlayer, renderers, load control).

- **media3-session:** MediaSession, MediaSessionService, MediaLibraryService, MediaController, notification provider.

- **media3-ui-compose / media3-ui-compose-material3:** optional state holders and ready-made Compose controls (e.g. play/pause button state). Custom UI in this project is built on top of them or directly from Player.Listener.

- **media3-cast:** CastPlayer for Phase 7.

- **media3-common-ktx:** Kotlin helpers for Player events.

**1.3 Build Configuration (Gradle Version** **Catalog)**

Use a single libs.versions.toml so every dependency version is changed in one place. Targets: minSdk 26 (needed for notification channels and modern audio APIs with no compat code), targetSdk and compileSdk set to the latest stable API level installed in Android Studio, Java/Kotlin JVM target 17.

` #  ``gradle``/``libs.versions.toml` `[versions]` `kotlin``  = "2.1.0" ` `agp``  = "8.7.3" ` `composeBom``  = "2025.01.00" ` `media3 = "1.11.1"` `room = "2.7.0"` `hilt = "2.52"` `datastore = "1.1.2"` `coil = "3.0.4"` `coroutines = "1.9.0"` `palette = "1.0.0"` `glance = "1.1.1"`  `[libraries]` ` media3-exoplayer = { module = "androidx.media3:media3-exoplayer",  ``version.ref``  = "media3" } ` ` media3-session = { module = "androidx.media3:media3-session",  ``version.ref``  = "media3" } ` ` media3-ui-compose = { module = "androidx.media3:media3-ui-compose",  ``version.ref``  = "media3" } ` ` media3-cast = { module = "androidx.media3:media3-cast",  ``version.ref``  = "media3" } ` `room-runtime = { module = "``androidx.room:room-runtime`` ",  ``version.ref``  = "room" } ` `room-``ktx``  = { module = " ``androidx.room:room-ktx`` ",  ``version.ref``  = "room" } ` `room-compiler = { module = "``androidx.room:room-compiler`` ",  ``version.ref``  = "room" } ` `datastore = { module = "``androidx.datastore:datastore`` ",  ``version.ref``  = "datastore" } ` ` coil-compose = { module = "io.coil-kt.coil3:coil-compose",  ``version.ref``  = "coil" } ` `hilt-android = { module = "``com.google.dagger:hilt-android`` ",  ``version.ref``  = "hilt" } ` `hilt-compiler = { module = "``com.google.dagger:hilt-android-compiler`` ",  ``version.ref``  = "hilt" } `

*Note: all version numbers except media3 are working defaults. Before the first commit, let Android Studio's Version* *Catalog* */ dependency update suggestions bump them to the latest stable; the architecture below does not depend on exact versions.*

`// app/``build.gradle.kts``  (essentials) ` `android {` `  namespace = "``com.amir.musicplayer``"` `  ``compileSdk``  = 35 ` `  ``defaultConfig``  {  ``minSdk``  = 26;  ``targetSdk``  = 35 } ` `  ``compileOptions``  { ` `    ``sourceCompatibility``  = JavaVersion.VERSION_17 ` `    ``targetCompatibility``  = JavaVersion.VERSION_17 ` `  }` `  ``kotlinOptions``  {  ``jvmTarget``  = "17" } ` `  ``buildFeatures``  { compose = true } ` `}` `dependencies {` `  implementation(platform(``libs.compose.bom``))` `  implementation(libs.media3.exoplayer)` `  implementation(libs.media3.session)` `  implementation(``libs.room.runtime``); implementation(``libs.room.ktx``)` `  ``ksp``(``libs.room.compiler`` )   // use KSP, not  ``kapt` `  implementation(``libs.hilt.android`` );  ``ksp``(``libs.hilt.compiler``)` `}`

**1.4 Layered Architecture (Clean Architecture + MVVM + Unidirectional Data Flow)**

The app is split into three layers. Dependencies only point inward: UI depends on Domain, Data depends on Domain, Domain depends on nothing Android-specific (except Media3 model types used at the player boundary).

- **UI layer (Compose):** Screens, composables, ViewModels. A ViewModel exposes exactly one immutable UiState via StateFlow and accepts UiEvents through plain functions. Composables never touch ExoPlayer, Room or MediaStore.

- **Domain layer:** Models (Track, Album, Artist, Playlist), repository interfaces, and use-cases (GetLibraryUseCase, ToggleFavoriteUseCase, BuildQueueUseCase). One public operator fun invoke per use-case.

- **Data layer:** Room database, MediaStore data source, DataStore, and the PlayerController that wraps MediaController. Implements the domain repository interfaces.

**Data flow rule:** Room is the single source of truth for the library. MediaStore is only a source that is synchronized into Room. The UI observes Room via Flow; it never observes MediaStore directly. Playback state has a second single source of truth: the ExoPlayer inside the service, mirrored to the UI through a MediaController.

**1.5 Package / Module Layout**

*Note: this is the single-module starting layout (everything* *inside :app). Section 0.8 shows the target multi-module structure. Mapping: data/ stays data/, domain/model becomes core/model, di/ stays in app/, playback/ stays playback/,* *ui/<feature> becomes feature/<feature>/ui,* *ui/theme and* *ui/components become core/designsystem. Follow this single-module layout first and split only when Section 0.8 says so.*

`com.amir.musicplayer` ` ├─  ``MusicApp.kt``                  (@HiltAndroidApp)` ` ├─  ``MainActivity.kt``              (single-activity, Compose host)` ` ├─ di/                          (Hilt modules:  ``DatabaseModule`` ,  ``PlayerModule`` ,  ``DataStoreModule``)` `├─ data/` `│  ├─ local/``db``/                 (``AppDatabase``, dao/, entity/, relation/)` `│  ├─ local/``mediastore``/         (``MediaStoreScanner`` ,  ``AudioCursorMapper``)` `│  ├─ local/``prefs``/              (``SettingsDataStore`` ,  ``PlaybackStateDataStore``)` `│  └─ repository/               (``LibraryRepositoryImpl`` ,  ``PlaylistRepositoryImpl``)` `├─ domain/` `│  ├─ model/                    (Track, Album, Artist, Playlist)` `│  ├─ repository/               (interfaces)` ` │  └─  ``usecase``/` `├─ playback/` ` │  ├─  ``PlaybackService.kt``        (``MediaSessionService``  /  ``MediaLibraryService``)` ` │  ├─  ``PlayerController.kt``       (``MediaController``  wrapper for the UI) ` ` │  ├─  ``QueueManager.kt` ` │  └─  ``audiofx``/                  (``EqualizerController``)` ` └─  ``ui``/` `   ├─ theme/                    (``Color`` , Type, Shapes,  ``MotionScheme``)` `    ├─  ``nowplaying``/ library/ playlists/ equalizer/ lyrics/ settings/` `    └─ components/               (shared  ``composables``)`

**1.6** **AndroidManifest** **Essentials**

` <uses-permission  ``android:name``="``android.permission.READ_MEDIA_AUDIO``"/>` ` <uses-permission  ``android:name``="``android.permission.READ_EXTERNAL_STORAGE`` "  ``android:maxSdkVersion``="32"/>` ` <uses-permission  ``android:name``="``android.permission.FOREGROUND_SERVICE``"/>` `<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK"/>` ` <uses-permission  ``android:name``="``android.permission.POST_NOTIFICATIONS``"/>` ` <uses-permission  ``android:name``="``android.permission.WAKE_LOCK``"/>`  ` <service  ``android:name``=".``playback.PlaybackService``"` `  ``android:exported``="true"` `  ``android:foregroundServiceType``="``mediaPlayback``">` `  <intent-filter>` `     <action  ``android:name``="androidx.media3.session.MediaSessionService"/>` `  </intent-filter>` `</service>`

Why exported="true": system components (notification, Bluetooth, Assistant, Android Auto) bind to the service through the MediaSession intent filter. Validation of callers happens in MediaSession.Callback.onConnect (Phase 4).

**1.7 Dependency Injection with Hilt**

- Singleton-scoped: AppDatabase, DAOs, DataStore, repositories, MediaStoreScanner.

- The ExoPlayer instance is NOT a Hilt singleton shared with the UI. It is created and owned by PlaybackService (ServiceScoped) so its lifetime equals the service lifetime. The UI reaches it only via MediaController.

- Dispatchers are injected through a qualifier (@IoDispatcher, @DefaultDispatcher) so tests can replace them with a TestDispatcher.

**1.8 Cross-Cutting Conventions**

- Coroutines: structured concurrency only. No GlobalScope. Repositories expose Flow; one-shot operations are suspend functions.

- Error model: sealed interface Result / UiState.Error with a user-facing message resource ID, never raw exception messages.

- Logging: Timber, with a debug-only tree. Never log file paths or user library data in release builds.

- Naming: Entities end with Entity, UI models with UiModel, DataStore keys in an object Keys.

- Git: Conventional Commits (feat, fix, perf, refactor, test, docs), one atomic commit per bullet in the phase commit roadmaps.

- Definition of Done for every phase: builds clean, unit tests green, no lint errors, manual test checklist for the phase executed on one API 26 device/emulator and one API 34+ device.

**2. Feature Matrix & Complexity Mapping**



| **Feature** | **Difficulty Level** | **Implementation Complexity** |
| --- | --- | --- |
| **Scan Local Audio Files** |  Easy | MediaStore.Audio.Media queries, ContentObserver pipelines, and dynamic runtime permission checks |
| **Play, Pause, Next, Previous** |  Easy | ExoPlayer control bindings, Player.Listener integration, and StateFlow stream mapping |
| **Material 3 UI Layouts** |  Easy | Declarative Compose components, Material3 Expressive Motion schemes, and adaptive Scaffold layouts |
| **Album Artwork Extraction** |  Easy | MediaMetadataRetriever thumbnail extraction, Coil AsyncImage pipelines, and disk/memory caching |
| **Background Audio Playback** |  Medium | Foreground service lifecycle binding via MediaSessionService and MediaSession token sharing |
| **Lock-Screen Controls** |  Medium | OS System Media Transport Controls integration via MediaSession metadata & playback state sync |
| **Notification Controls** |  Medium | Media3 DefaultMediaNotificationProvider customization and custom NotificationAction command routing |
| **Playlists &** **Favorites** |  Medium | Room DB relational schemas, PlaylistTrackCrossRef junction tables, and transactional Flow DAOs |
| **Shuffle & Repeat Modes** |  Medium | Fisher-Yates dynamic queue manager state machine and ExoPlayer ShuffleOrder customization |
| **Gapless Playback** |  Medium | ExoPlayer playlist playback (setMediaItems) with native gapless transitions, correct encoder-delay metadata, and next-item pre-buffering |
| **Equalizer Integration** |  Hard | AudioSessionId attachment to android.media.audiofx.Equalizer, BassBoost, and Virtualizer nodes |
| **Synchronized Lyrics** |  Hard | LRC timestamp parser, SYLT/USLT frame metadata reader, and position-synced LazyColumn UI |
| **Chromecast Support** |  Hard | Media3 Cast Extension (CastPlayer integration), remote session handoffs, and queue synchronization |
**3. Implementation Roadmap**

**Phase 1: Music Scanning and Library Engine**

- **1.1 Permission Handling & Storage Access:** Implement dynamic runtime permissions targeting Android 13+ (READ_MEDIA_AUDIO) with backward compatibility for older API levels using READ_EXTERNAL_STORAGE. Provide clear UX fallbacks and permission rationale dialogs.

- **1.2** **MediaStore** **Query Pipeline:** Construct a reactive ContentObserver and Flow-based repository to query MediaStore.Audio.Media.EXTERNAL_CONTENT_URI. Filter out non-music audio, voice notes, and short sound effects using duration thresholds (e.g., > 30s) and mime types.

- **1.3 Room Persistence Layer:** Design Room DB entities for TrackEntity, AlbumEntity, and ArtistEntity. Implement incremental scanning sync logic to update local DB records efficiently without re-indexing unchanged files.

**Phase 1 – Technical Deep Dive**

**Goal / story:** At the end of Phase 1 the app launches, asks for audio permission, scans the device and shows a plain (unstyled) list of every song, album and artist, served from Room. No playback yet. This phase creates the data foundation every later phase depends on, so correctness of IDs and incremental sync matters more than speed of delivery.

**Prerequisites:** project created from the Empty Compose Activity template, version catalog and Hilt wired (Section 1.3 and 1.7), package layout created (Section 1.5).

**P1-A  Permission** **flow (step by step)**

- Choose the permission by API level: Build.VERSION.SDK_INT >= 33 uses READ_MEDIA_AUDIO, otherwise READ_EXTERNAL_STORAGE.

- Use rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) inside a PermissionGate composable. Do not request in onCreate.

- States modelled as a sealed interface: Granted, NotRequested, Denied(canAskAgain = true), PermanentlyDenied. Detect PermanentlyDenied with shouldShowRequestPermissionRationale() == false after a denial.

- NotRequested/Denied: show a rationale screen explaining that the app only reads audio files on the device, with a Grant button. PermanentlyDenied: show a button that opens Settings via Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) with the package URI.

- Re-check the permission in onResume (Lifecycle ON_RESUME effect) so the app recovers when the user grants it from Settings.

- Android 14+ partial media access applies to images/video only; audio is all-or-nothing, so no partial-access handling is required.

- Request POST_NOTIFICATIONS later (Phase 4), not here, to keep the first-run flow to one dialog.

**P1-A.2**  **PermissionGate** **composable (reference code)**

`@Composable` ` fun  ``PermissionGate``(content: @Composable () -> Unit) {` `  ``val``   ``ctx``  =  ``LocalContext.current` `  ``val``  activity =  ``ctx.findActivity`` ()   // small helper that unwraps  ``ContextWrapper` `  ``val``  permission = if ( ``Build.VERSION.SDK_INT``  >= 33)  ``Manifest.permission.READ_MEDIA_AUDIO` `                    else  ``Manifest.permission.READ_EXTERNAL_STORAGE` `   fun check() =  ``ContextCompat.checkSelfPermission``(``ctx`` , permission) ==  ``PackageManager.PERMISSION_GRANTED` `   var granted by remember {  ``mutableStateOf``(check()) }` `   var  ``askedOnce``  by  ``rememberSaveable``  {  ``mutableStateOf``(false) }` `  ``val``  launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ` `     granted = it;  ``askedOnce``  = true ` `  }` `  ``val``  owner =  ``LocalLifecycleOwner.current` `  ``DisposableEffect``(owner) {` `    ``val``   ``obs``  =  ``LifecycleEventObserver``  { _, e -> if (e ==  ``Lifecycle.Event.ON_RESUME``) granted = check() }` `    ``owner.lifecycle.addObserver``(``obs`` );  ``onDispose``  {  ``owner.lifecycle.removeObserver``(``obs``) }` `  }` `  if (granted) content() else {` `    ``val``   ``permanentlyDenied``  =  ``askedOnce``  && ` `      !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)` `    ``PermissionRationaleScreen``(` `      ``permanentlyDenied``  =  ``permanentlyDenied``,` `      ``onGrant``  = {  ``launcher.launch``(permission) },` `      ``onOpenSettings``  = { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ` `        ``Uri.fromParts`` ("package",  ``ctx.packageName``, null))) })` `  }` `}`

**P1-B  Domain** **models**

`data class Track(` `  ``val``  id: Long,            //  ``MediaStore``  _ID ` `  ``val``   ``uri``: String,         // content://media/external/audio/media/<id>` `  ``val``  title: String, ` `  ``val``   ``artistId`` : Long,  ``val``   ``artistName``: String,` `  ``val``   ``albumId`` : Long,  ``val``   ``albumTitle``: String,` `  ``val``   ``durationMs``: Long,` `  ``val``   ``trackNumber`` : Int,  ``val``   ``discNumber``: Int,` `  ``val``  year: Int, ` `  ``val``   ``mimeType``: String,` `  ``val``   ``sizeBytes``: Long,` `  ``val``   ``dateAddedSec`` : Long,  ``val``   ``dateModifiedSec``: Long,` `  ``val``   ``albumArtUri``: String, // content://media/external/audio/albumart/<albumId>` `  ``val``   ``isFavorite``: Boolean = false` `)`

**P1-C  Room** **entities**

`@Entity(tableName = "tracks",` `  indices = [Index("``albumId``"), Index("``artistId``"), Index("title"), Index("``dateModifiedSec``")])` ` data class  ``TrackEntity``(` `   @PrimaryKey  ``val``  id: Long,   // reuse  ``MediaStore``  _ID so sync is an  ``upsert``  by key ` `  ``val``   ``uri`` : String,  ``val``  title: String, ` `  ``val``   ``artistId`` : Long,  ``val``   ``artistName``: String,` `  ``val``   ``albumId`` : Long,  ``val``   ``albumTitle``: String,` `  ``val``   ``durationMs`` : Long,  ``val``   ``trackNumber`` : Int,  ``val``   ``discNumber``: Int,` `  ``val``  year: Int,  ``val``   ``mimeType`` : String,  ``val``   ``sizeBytes``: Long,` `  ``val``   ``dateAddedSec`` : Long,  ``val``   ``dateModifiedSec``: Long,` `  ``val``   ``isFavorite``: Boolean = false,   // owned by app, NEVER overwritten by scans` `  ``val``   ``lastSeenScanId``: Long = 0       // used to detect deleted files` `)`  `@Entity(tableName = "albums")` ` data class  ``AlbumEntity`` (@PrimaryKey  ``val``  id: Long,  ``val``  title: String, ` `  ``val``   ``artistName`` : String,  ``val``   ``trackCount`` : Int,  ``val``   ``firstYear``: Int)`  `@Entity(tableName = "artists")` ` data class  ``ArtistEntity`` (@PrimaryKey  ``val``  id: Long,  ``val``  name: String, ` `  ``val``   ``trackCount`` : Int,  ``val``   ``albumCount``: Int)`

**Critical rule:** isFavorite lives on the track row but the scan sync must use an update-by-columns query (or a separate FavoriteEntity table) so a re-scan never resets user data. Recommended: a separate table favorites(trackId PRIMARY KEY, addedAt) joined at query time. This also survives a track row being deleted and re-created when the file reappears.

**P1-D**  **MediaStore** **query**

`val``  collection =  ``MediaStore.Audio.Media.getContentUri``(``MediaStore.VOLUME_EXTERNAL``)` `val``  projection =  ``arrayOf``(` `  ``Media._ID`` ,  ``Media.TITLE`` ,  ``Media.ARTIST_ID`` ,  ``Media.ARTIST`` ,  ``Media.ALBUM_ID`` ,  ``Media.ALBUM``,` `  ``Media.DURATION`` ,  ``Media.TRACK`` ,  ``Media.YEAR`` ,  ``Media.MIME_TYPE`` ,  ``Media.SIZE``,` `  ``Media.DATE_ADDED`` ,  ``Media.DATE_MODIFIED`` ,  ``Media.DISPLAY_NAME``)` `val``  selection = "${ ``Media.IS_MUSIC``} != 0 AND ${``Media.DURATION``} >= ?"` `val``   ``args``  =  ``arrayOf``(``minDurationMs.toString``())   // default 30_000, user-configurable` `val``  sort = "${ ``Media.TITLE``} COLLATE NOCASE ASC"`

- **Paging:** do NOT page. A library of tens of thousands of rows is read in one query and written to Room in one transaction; the UI pages from Room, not from MediaStore. If a query ever has to be limited, use the Bundle overload of ContentResolver.query() with QUERY_ARG_SQL_SELECTION, QUERY_ARG_SQL_SELECTION_ARGS, QUERY_ARG_SQL_SORT_ORDER, QUERY_ARG_LIMIT and QUERY_ARG_OFFSET (API 26+).

- **Disc and track decoding (with caveat):** many files store disc and track together in the TRACK column (e.g. 2005 = disc 2, track 5). This is a convention, not a guarantee. Apply the split ONLY when value >= 1000: disc = value / 1000, track = value % 1000; otherwise disc = 1 and track = value. An album with a genuine track number of 1000 or more is extremely rare, so this rule is safe in practice.

- DURATION can be 0 or null for corrupt files: skip rows where it is below the threshold.

- Always read with getColumnIndexOrThrow once, outside the while loop. Use cursor.use { } so it is always closed.

- Build the track URI with ContentUris.withAppendedId(collection, id). Never store raw file paths; paths are not accessible on scoped storage.

- **Album art:** the legacy ALBUM_ART column and albumart URI are deprecated and unreliable. Use this fallback order and stop at the first success: (1) on API 29+ ContentResolver.loadThumbnail(trackUri, Size(512, 512), null); (2) MediaMetadataRetriever.setDataSource(context, trackUri) then embeddedPicture decoded with BitmapFactory (use inSampleSize for large pictures); (3) a folder image (cover.jpg / folder.jpg) when accessible; (4) a generated placeholder showing the first letter of the album. Wrap this in a custom Coil Fetcher and Keyer keyed by albumId so the result is cached and the same album is never decoded twice. Decode on Dispatchers.IO, never on the main thread.

- **Blank or unknown tags:** when ARTIST equals "<unknown>" display "Unknown Artist"; when TITLE is blank use the file name from DISPLAY_NAME.

**P1-D.2**  **queryMediaStore() reference implementation**

` private fun  ``queryMediaStore``(``minDurationMs``: Long): List<``TrackEntity``> {` `  ``val``  collection =  ``MediaStore.Audio.Media.getContentUri``(``MediaStore.VOLUME_EXTERNAL``)` `  ``val``  out =  ``ArrayList``<``TrackEntity``>()` `  ``ctx.contentResolver.query`` (collection, projection, selection,  ``arrayOf``(``minDurationMs.toString``()), sort)?.use { c ->` `    ``val``   ``iId``  =  ``c.getColumnIndexOrThrow``(``Media._ID``)` `    ``val``   ``iTitle``  =  ``c.getColumnIndexOrThrow``(``Media.TITLE``)` `    ``val``   ``iArtistId``  =  ``c.getColumnIndexOrThrow``(``Media.ARTIST_ID``)` `    ``val``   ``iArtist``  =  ``c.getColumnIndexOrThrow``(``Media.ARTIST``)` `    ``val``   ``iAlbumId``  =  ``c.getColumnIndexOrThrow``(``Media.ALBUM_ID``)` `    ``val``   ``iAlbum``  =  ``c.getColumnIndexOrThrow``(``Media.ALBUM``)` `    ``val``   ``iDur``  =  ``c.getColumnIndexOrThrow``(``Media.DURATION``)` `    ``val``   ``iTrack``  =  ``c.getColumnIndexOrThrow``(``Media.TRACK``)` `    ``val``   ``iYear``  =  ``c.getColumnIndexOrThrow``(``Media.YEAR``)` `    ``val``   ``iMime``  =  ``c.getColumnIndexOrThrow``(``Media.MIME_TYPE``)` `    ``val``   ``iSize``  =  ``c.getColumnIndexOrThrow``(``Media.SIZE``)` `    ``val``   ``iAdded``  =  ``c.getColumnIndexOrThrow``(``Media.DATE_ADDED``)` `    ``val``   ``iMod``  =  ``c.getColumnIndexOrThrow``(``Media.DATE_MODIFIED``)` `    ``val``   ``iName``  =  ``c.getColumnIndexOrThrow``(``Media.DISPLAY_NAME``)` `    while (``c.moveToNext``()) {` `      ``val``  id =  ``c.getLong``(``iId``)` `      ``val``  raw =  ``c.getInt``(``iTrack``)` `      ``val``  artist =  ``c.getString``(``iArtist``)?.``takeIf``  { it != "<unknown>" &&  ``it.isNotBlank``() } ?: "Unknown Artist"` `      ``val``  title =  ``c.getString``(``iTitle``)?.``takeIf``  {  ``it.isNotBlank`` () } ?:  ``c.getString``(``iName``).``substringBeforeLast``('.')` `       out +=  ``TrackEntity``(` `         id = id,  ``uri``  =  ``ContentUris.withAppendedId``(collection, id).``toString``(),` `         title = title,  ``artistId``  =  ``c.getLong``(``iArtistId`` ),  ``artistName``  = artist, ` `        ``albumId``  =  ``c.getLong``(``iAlbumId`` ),  ``albumTitle``  =  ``c.getString``(``iAlbum``) ?: "Unknown Album",` `        ``durationMs``  =  ``c.getLong``(``iDur``),` `        ``discNumber``  = if (raw >= 1000) raw / 1000 else 1, ` `        ``trackNumber``  = if (raw >= 1000) raw % 1000 else raw, ` `         year =  ``c.getInt``(``iYear`` ),  ``mimeType``  =  ``c.getString``(``iMime``) ?: "audio/*",` `        ``sizeBytes``  =  ``c.getLong``(``iSize`` ),  ``dateAddedSec``  =  ``c.getLong``(``iAdded`` ),  ``dateModifiedSec``  =  ``c.getLong``(``iMod``))` `    }` `  }` `  return out` `}`

DISPLAY_NAME is already part of the projection in P1-D above; the title fallback uses it.

**P1-D.3  Bundle** **query overload (only if limiting is ever needed)**

Default decision: do not page MediaStore. This section exists so nobody has to guess the argument keys. Use it for a "recently added" shelf (e.g. latest 50 tracks) or a diagnostic query, not for the main library sync.

`val``   ``args``  = Bundle().apply { ` `  ``putString``(``ContentResolver.QUERY_ARG_SQL_SELECTION``, "${``Media.IS_MUSIC``} != 0 AND ${``Media.DURATION``} >= ?")` `  ``putStringArray``(``ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS`` ,  ``arrayOf``("30000"))` `  ``putStringArray``(``ContentResolver.QUERY_ARG_SORT_COLUMNS`` ,  ``arrayOf``(``Media.DATE_ADDED``))` `  ``putInt``(``ContentResolver.QUERY_ARG_SORT_DIRECTION`` ,  ``ContentResolver.QUERY_SORT_DIRECTION_DESCENDING``)` `  ``putInt``(``ContentResolver.QUERY_ARG_LIMIT``, 50)` `  ``putInt``(``ContentResolver.QUERY_ARG_OFFSET``, 0)     // next page: 50, 100, ...` `}` `ctx.contentResolver.query`` (collection, projection,  ``args`` , null)?.use { c -> /* same loop as  ``queryMediaStore``  */ } `

- Use QUERY_ARG_SORT_COLUMNS plus QUERY_ARG_SORT_DIRECTION in the Bundle form instead of a raw "ORDER BY" string; the Bundle form does not accept a SQL sort string with LIMIT appended.

- Paging is worth it only when a single result set would exceed roughly 100,000 rows or when the UI reads MediaStore directly. Neither applies here because the UI reads Room.

- The Bundle overload is available from API 26, which matches minSdk, so no version check is needed.

**P1-D.4  Disc** **number: prefer the real tag when available**

- On API 30+ add MediaStore.Audio.Media.DISC_NUMBER to the projection. It is a String (such as "2" or "2/3"); parse the part before "/" with toIntOrNull().

- If DISC_NUMBER is present and parses, use it as discNumber and use TRACK as trackNumber unchanged (but still strip a disc prefix when TRACK >= 1000).

- If it is missing (API below 30 or empty), fall back to the TRACK decoding rule above.

`val``   ``discTag``  = if ( ``Build.VERSION.SDK_INT``  >= 30) ` `  c.getString(iDisc)``?.substringBefore``('/')``?.trim``()``?.toIntOrNull``() else null` `val``  disc =  ``discTag``  ? ``: if (raw >= 1000) raw / 1000 else 1` `val``  track = if (raw >= 1000) raw % 1000 else raw `

**P1-D.5  Album** **art loader and Coil integration (reference code)**

The loader returns a Bitmap using the fallback order from the Album art bullet. Coil is told to use it by registering a custom Keyer (so the cache key is the albumId) and a custom Fetcher for the model type AlbumArt. The Coil 3 interface names are shown; check them against the Coil version in the catalog when implementing.

` data class  ``AlbumArt``(``val``   ``albumId`` : Long,  ``val``   ``trackUri`` : Uri,  ``val``   ``albumTitle``: String)`  ` class  ``ArtworkLoader``  @Inject  ``constructor(`` @ApplicationContext private  ``val``   ``ctx``: Context) {` `   suspend fun  ``load(`` a:  ``AlbumArt`` ,  ``sizePx`` : Int): Bitmap? =  ``withContext``(Dispatchers.IO) {` `    // 1) system thumbnail (API 29+)` `    if (``Build.VERSION.SDK_INT``  >= 29) { ` `      ``runCatching``  {  ``ctx.contentResolver.loadThumbnail``(``a.trackUri``, Size(``sizePx`` ,  ``sizePx``), null) }` `        .``getOrNull`` ()?.let {  ``return@withContext``  it } ` `    }` `    // 2) embedded picture` `    ``runCatching``  { ` `      ``MediaMetadataRetriever``().use { r ->` `        ``r.setDataSource``(``ctx`` ,  ``a.trackUri``)` `        r.``embeddedPicture``?.let { bytes ->` `          ``val``  o =  ``BitmapFactory.Options`` ().apply {  ``inJustDecodeBounds``  = true } ` `          ``BitmapFactory.decodeByteArray`` (bytes, 0,  ``bytes.size``, o)` `          ``o.inSampleSize``  =  ``maxOf`` (1,  ``minOf``(``o.outWidth`` ,  ``o.outHeight`` ) /  ``sizePx``)` `          ``o.inJustDecodeBounds``  = false ` `          ``BitmapFactory.decodeByteArray`` (bytes, 0,  ``bytes.size``, o)` `        }` `      }` `    }.``getOrNull``()   // null falls through to the placeholder` `  }` `}`  ` // Coil 3 wiring (registered once in the  ``ImageLoader``  builder) ` ` class  ``AlbumArtKeyer``  : Keyer< ``AlbumArt`` > { override fun key(data:  ``AlbumArt``, options: Options) = "album:${``data.albumId``}" }`  ` class  ``AlbumArtFetcher`` (private  ``val``  data:  ``AlbumArt`` , private  ``val``  loader:  ``ArtworkLoader``,` `                       private  ``val``  options: Options) : Fetcher { ` `   override suspend fun fetch():  ``FetchResult``? {` `    ``val``  bmp =  ``loader.load``(data, 512``) ?``: return null      // null => Coil shows the error/placeholder painter` `     return  ``ImageFetchResult``(``bmp.asImage`` (),  ``isSampled``  = true,  ``dataSource``  =  ``DataSource.DISK``)` `  }` `   class  ``Factory(`` private  ``val``  loader:  ``ArtworkLoader``) :``   ``Fetcher.Factory``<``AlbumArt``> {` `     override fun  ``create(`` data:  ``AlbumArt`` , options: Options,  ``imageLoader`` :  ``ImageLoader`` ) =  ``AlbumArtFetcher``(``data, loader, options)` `  }` `}`

- Placeholder (step 4): pass a placeholder/error painter to AsyncImage that draws the first letter of albumTitle on a colour derived from albumId.hashCode(). Coil shows it whenever the fetcher returns null.

- Request the 512 px size for the UI and 128 px for theme extraction; Coil keeps them as separate memory-cache entries because the size is part of the request.

- Because the Keyer uses albumId, every track of the same album shares one cached image. If per-track embedded art must be supported, change the key to "track:" + trackId and accept the larger cache.

**P1-E  Scanner** **and incremental sync algorithm**

- 1. Increment a scanId (a Long from System.currentTimeMillis()).

- 2. Query MediaStore into a list of TrackEntity on Dispatchers.IO.

- 3. Compare with Room: load Map<id, dateModifiedSec> for all tracks (cheap query).

- 4. For each MediaStore row: if the id is not in the map, insert; if dateModifiedSec differs, update; otherwise only touch lastSeenScanId.

- 5. Run everything inside db.withTransaction { } so the UI never sees a half-synced library.

- 6. Delete tracks whose lastSeenScanId != scanId (files removed from the device).

- 7. Rebuild albums and artists with aggregate SQL (INSERT ... SELECT albumId, albumTitle, COUNT(*) ... GROUP BY albumId) rather than loops in Kotlin.

- 8. Emit ScanState.Idle. During the process emit ScanState.Scanning(progress, total) from a MutableStateFlow so a progress indicator can be shown.

` sealed interface  ``ScanState``  { ` `   data object Idle :  ``ScanState` `  data class Scanning(``val``  done: Int,  ``val``  total: Int) :  ``ScanState` `  data class Failed(``val``  reason: String) :  ``ScanState` `}`  ` class  ``MediaStoreScanner``  @Inject constructor( ` `   @ApplicationContext private  ``val``   ``ctx``: Context,` `   private  ``val``   ``db`` :  ``AppDatabase``,` `   @IoDispatcher private  ``val``  io:  ``CoroutineDispatcher` `) {` `   private  ``val``  _state =  ``MutableStateFlow``<``ScanState``>(``ScanState.Idle``)` `  ``val``  state:  ``StateFlow``<``ScanState``> = _state`  `  suspend fun scan(``minDurationMs`` : Long) =  ``withContext``(io) {` `    ``runCatching``  { ` `      ``val``   ``scanId``  =  ``System.currentTimeMillis``()` `      ``val``  rows =  ``queryMediaStore``(``minDurationMs``)` `      _``state.value``  =  ``ScanState.Scanning`` (0,  ``rows.size``)` `      ``db.withTransaction``  { ` `        ``val``  known =  ``db.trackDao``().``idsWithModified`` ().associate { it.id to  ``it.dateModifiedSec``  } ` `        ``val``  ( ``toUpsert`` , unchanged) =  ``rows.partition``  { known[it.id] !=  ``it.dateModifiedSec``  } ` `        ``db.trackDao``().``upsertAll``(``toUpsert.map``  {  ``it.copy``(``lastSeenScanId``  =  ``scanId``) })` `        ``db.trackDao``().``touchSeen``(``unchanged.map``  { it.id },  ``scanId``)` `        ``db.trackDao``().``deleteNotSeen``(``scanId``)` `        ``db.libraryDao``().``rebuildAlbumsAndArtists``()` `      }` `    }.``onFailure``  { _ ``state.value``  =  ``ScanState.Failed``(``it.message``  ?: "scan") } ` `     .``onSuccess``  { _ ``state.value``  =  ``ScanState.Idle``  } ` `  }` `}`

**SQLite limit:** a single query supports at most 999 bound variables on old Android versions. touchSeen(ids) must chunk the list (ids.chunked(500)) or use a temp table.

**P1-F**  **ContentObserver** **for live updates**

- Register a ContentObserver on MediaStore.Audio.Media.EXTERNAL_CONTENT_URI with notifyForDescendants = true, wrapped in callbackFlow { ... awaitClose { unregister } }.

- Apply debounce(2000) and conflate: file copies trigger dozens of notifications.

- Collect the flow in an application-scoped coroutine (a Hilt-provided CoroutineScope with SupervisorJob) and call scanner.scan(). Guard with a Mutex so two scans never overlap.

- Also trigger one scan at cold start, and on pull-to-refresh in the library screen.

- Optional: MediaScannerConnection.scanFile() when the app itself downloads or edits a file.

**P1-F.2**  **ContentObserver** **as a Flow (reference code)**

` fun  ``mediaStoreChanges`` (): Flow<Unit> =  ``callbackFlow``  { ` `  ``val``  observer = object :  ``ContentObserver``(Handler(``Looper.getMainLooper``())) {` `     override fun  ``onChange``(``selfChange`` : Boolean) {  ``trySend``(Unit) }` `  }` `  ``ctx.contentResolver.registerContentObserver``(` `    ``MediaStore.Audio.Media.EXTERNAL_CONTENT_URI``, true, observer)` `  ``trySend``(Unit)   // initial scan on first collection` `  ``awaitClose``  {  ``ctx.contentResolver.unregisterContentObserver``(observer) }` `}.debounce(2_000).conflate()`  `// App-scoped initializer, started once permission is granted:` `appScope.launch``  { ` `  ``mediaStoreChanges`` ().collect {  ``mutex.withLock``  {  ``scanner.scan``(``settings.minDurationMs.first``()) } }` `}`

**P1-G  DAOs**

` @Dao interface  ``TrackDao``  { ` `   @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE") fun  ``observeAll``(): Flow<List<``TrackEntity``>>` `   @Query("SELECT * FROM tracks WHERE  ``albumId``  = : ``albumId``  ORDER BY  ``discNumber`` ,  ``trackNumber``")` `   fun  ``observeByAlbum``(``albumId``: Long): Flow<List<``TrackEntity``>>` `   @Query("SELECT id,  ``dateModifiedSec``  FROM tracks") suspend fun  ``idsWithModified``(): List<``IdModified``>` `   @Upsert suspend fun  ``upsertAll``(items: List<``TrackEntity``>)` `   @Query("UPDATE tracks SET  ``lastSeenScanId``  = : ``scanId``  WHERE id IN (:ids)") ` `   suspend fun  ``touchSeen`` (ids: List<Long>,  ``scanId``: Long)` `   @Query("DELETE FROM tracks WHERE  ``lastSeenScanId``  != : ``scanId`` ") suspend fun  ``deleteNotSeen``(``scanId``: Long)` `   @Query("SELECT * FROM tracks WHERE title LIKE '%' || :q || '%' OR  ``artistName``  LIKE '%' || :q || '%' LIMIT 100") ` `  fun search(q: String): Flow<List<``TrackEntity``>>` `}`

**P1-H**  **ViewModel** **and temporary UI**

- LibraryViewModel combines trackDao.observeAll() with scanner.state into LibraryUiState(tracks, isScanning, error) using combine and stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initial).

- Temporary UI: LazyColumn with key = { it.id } showing title, artist and formatted duration. Styling is deferred to Phase 3.

- Empty state: when permission is granted and the list is empty after a scan, show "No music found" with a rescan button and the current minimum-duration filter.

**P1-I  Edge** **cases to handle in this phase**

- Android 10+ scoped storage: files on SD cards appear under their own volume; VOLUME_EXTERNAL covers all.

- Duplicate tracks with the same tags but different files stay separate (id is the identity).

- Non-ASCII titles and sorting: use COLLATE NOCASE and, later, a Collator for locale-aware ordering.

- Library of 20,000+ tracks: keep sync inside one transaction and avoid loading all entities into a list more than once.

- User revokes permission while the app is open: the scan fails with SecurityException; catch it and move PermissionGate back to Denied.

- Corrupt rows (null title, duration 0): skipped or normalised, never crash the scan.

**P1-J  Test** **plan**

- Unit: cursor-to-entity mapper (disc/track decoding, unknown artist, blank title).

- Instrumented Room tests with an in-memory database: upsert idempotency, deleteNotSeen, album aggregation, favorites survive a rescan.

- Fake MediaStore source (interface) so the sync algorithm can be tested with 3 scan snapshots: initial, one file added, one file removed, one file modified.

- Manual: push 5 sample mp3 files with adb push, trigger MediaScannerConnection, confirm they appear within 2-3 seconds without restarting the app.

**P1-K  Atomic** **commit roadmap for Phase 1**

- chore: set up version catalog, Hilt and package skeleton

- feat(data): add Room entities, DAOs and AppDatabase

- feat(data): implement MediaStoreScanner with incremental sync

- feat(data): add ContentObserver flow with debounce

- feat(permission): add PermissionGate with rationale and settings fallback

- feat(ui): temporary library list screen

- test: add mapper, DAO and sync tests

**P1-L  Acceptance** **criteria**

- Fresh install on API 26 and API 34 requests the correct permission once.

- Library appears from Room in under 1 second on the second launch (no waiting for a rescan).

- Adding or deleting a file on the device updates the list without user action.

- Favorites (even if only set via a debug button) persist through a rescan.

- No ANR or dropped frames during the scan of at least 5,000 tracks.

**Phase 2: Media3** **ExoPlayer** **& Playback Architecture**

- **2.1** **ExoPlayer** **Instance Configuration & Audio Attributes:** Instantiate and configure ExoPlayer.Builder. Audio offload is enabled through AudioOffloadPreferences in the track selection parameters (see P2-B), not through a custom renderers factory. Configure audio attributes using AudioAttributes.Builder with USAGE_MEDIA and CONTENT_TYPE_MUSIC. Tune buffering strategy via DefaultLoadControl to specify optimal min/max buffer durations for seamless local playback.

- **2.2 Playback Controller & State Unification Architecture:** Encapsulate ExoPlayer inside a clean Architecture Repository / Controller interface (MusicPlayerControllerImpl). Attach a Player.Listener to capture state changes (onPlaybackStateChanged, onIsPlayingChanged, onMediaItemTransition). Expose immutable UI states (Idle, Buffering, Ready, Ended) and high-frequency position ticks via Kotlin StateFlow<PlaybackState>.

- **2.3 Transport & Audio Focus Management:** Enable automatic audio focus handling in ExoPlayer using setHandleAudioFocus(true). Implement custom listeners to process focus loss states (e.g., AUDIOFOCUS_LOSS_TRANSIENT, AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK), smoothly pausing or ducking audio volume during incoming phone calls, notifications, or competing media apps.

**Phase 2 – Technical Deep Dive**

**Goal / story:** at the end of Phase 2, tapping a song in the Phase 1 list plays it. The player lives in a service (so it survives the UI), the UI talks to it through a controller, play/pause/next/previous/seek work, the queue and position are visible as state, and audio focus, headset unplug and file errors are handled. There is still no polished UI (Phase 3) and no rich notification behaviour (Phase 4), but the architecture built here is the final one.

**Prerequisites:** Phase 1 finished (Track model, library repository). Add kotlinx-coroutines-guava to the catalog; it provides await() and future { } to bridge Media3 ListenableFuture APIs to coroutines.

**P2-A  Architecture** **decision: service owns the player, UI uses a** **MediaController**

- PlaybackService (a MediaSessionService) creates ExoPlayer and a MediaSession. This is the only place ExoPlayer is created.

- The UI layer never holds ExoPlayer. It connects to the session with a MediaController built from a SessionToken(context, ComponentName(context, PlaybackService::class.java)). The same MediaController API is what Bluetooth, notification and Android Auto use, so the app has one control path.

- PlayerController (interface, in the playback package) hides MediaController from ViewModels. Fake implementations are used in all ViewModel tests.

- Threading: ExoPlayer and MediaController must be used on their application looper, which is the main thread by default. The app-scoped CoroutineScope that owns the controller connection must use Dispatchers.Main.immediate.

- Phase 2 creates a minimal service (player + session + callback) and the manifest entry from Section 1.6. Phase 4 hardens its lifecycle and adds notification behaviour; do not rebuild it.

**P2-B**  **ExoPlayer** **configuration (inside** **PlaybackService)**

` private fun  ``buildPlayer`` ():  ``ExoPlayer``  { ` `  ``val``   ``attrs``  =  ``AudioAttributes.Builder``()` `    .``setUsage``(C.USAGE_MEDIA)` `    .``setContentType``(C.AUDIO_CONTENT_TYPE_MUSIC)` `    .build()` `  ``val``   ``loadControl``  =  ``DefaultLoadControl.Builder``()` `     // min, max,  ``bufferForPlayback`` ,  ``bufferForPlaybackAfterRebuffer``  ( ``ms``)` `    .``setBufferDurationsMs``(15_000, 50_000, 1_000, 2_000)` `    .build()` `   return  ``ExoPlayer.Builder``(this)` `    .``setAudioAttributes``(``attrs`` , /*  ``handleAudioFocus``  = */ true)   // focus loss, ducking, resume ` `    .``setHandleAudioBecomingNoisy``(true)                          // pause on headset unplug / BT disconnect` `    .``setWakeMode``(C.WAKE_MODE_LOCAL)                             // keep CPU awake for local files (needs WAKE_LOCK)` `    .``setLoadControl``(``loadControl``)` `    .build()` `    .apply {` `      ``trackSelectionParameters``  =  ``trackSelectionParameters.buildUpon``()` `        .``setAudioOffloadPreferences``(` `          ``AudioOffloadPreferences.Builder``()` `            .setAudioOffloadMode(AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)` `            .``setIsGaplessSupportRequired``(true)` `            .build())` `        .build()` `      ``repeatMode``  =  ``Player.REPEAT_MODE_OFF` `    }` `}`

- **Audio attributes +** **handleAudioFocus** **= true** is the whole audio-focus implementation. ExoPlayer pauses on a permanent or transient focus loss, lowers volume for "can duck" loss, and resumes after a transient loss. Do not write a custom AudioManager focus listener; two focus handlers fight each other.

- **setHandleAudioBecomingNoisy(true)** pauses when headphones are unplugged or a Bluetooth device disconnects. This replaces a manual ACTION_AUDIO_BECOMING_NOISY receiver.

- **Wake mode:** WAKE_MODE_LOCAL holds a CPU wake lock while playing local files so playback continues with the screen off. Use WAKE_MODE_NETWORK only for streaming (Option B).

- **Load control:** the defaults are tuned for video streaming. For local audio, a smaller buffer saves memory; the values above are safe starting points. Invariant: maxBuffer >= minBuffer >= bufferForPlaybackAfterRebuffer >= bufferForPlayback, otherwise the builder throws.

- **Audio offload** lets the DSP decode while the CPU sleeps, reducing battery use on long listening sessions. It only activates on devices and formats that support it and silently falls back otherwise. Keep the gapless flag true so offload never breaks gapless playback. Offload is a power optimisation; test that EQ (Phase 6) still works with it on, and expose a Settings switch to turn it off if a device misbehaves.

- **Gapless playback** is built in for formats that carry encoder delay and padding metadata (MP3 with a LAME/Xing header, AAC/M4A, FLAC, Ogg Vorbis/Opus). Provide the full album as one playlist with setMediaItems(); do not play one item at a time. The older "ConcatenatingMediaSource" API is obsolete; the playlist is the player queue.

- **Seek behaviour:** ExoPlayer implements "previous" as restart-current-track when more than 3 seconds have played, otherwise go to the previous track. Keep this default; it matches user expectation and is configurable with setMaxSeekToPreviousPositionMs().

- **Unstable API:** AudioOffloadPreferences and some other Media3 classes require @OptIn(UnstableApi::class). Isolate them in this one file as required by Section 0.2.

**P2-C**  **MediaItem** **mapping (the most common source of bugs)**

A MediaController cannot send a playable URI to the service on its own: Media3 removes localConfiguration (the URI) from MediaItems that cross the session boundary for security. The client sends only a stable mediaId plus metadata, and the service resolves the real URI itself from Room. This also prevents other apps from making the service open arbitrary URIs.

`// playback/``MediaItemMapper.kt``  (shared by UI side and service side)` ` fun  ``Track.toMediaItem`` ():  ``MediaItem``  =  ``MediaItem.Builder``()` `  .``setMediaId``(``id.toString``())` `  .``setUri``(``uri``)                                   // only honoured on the service side` `  .``setMediaMetadata``(` `    ``MediaMetadata.Builder``()` `      .setTitle(title).setArtist(artistName).setAlbumTitle(albumTitle)` `      .``setTrackNumber``(``trackNumber``).``setDiscNumber``(``discNumber``)` `      .``setDurationMs``(``durationMs``)` `      .``setArtworkUri``(``Uri.parse``(``albumArtUri``))` `      .``setIsPlayable``(true).``setIsBrowsable``(false)` `      .``setMediaType``(``MediaMetadata.MEDIA_TYPE_MUSIC``)` `      .build())` `  .build()`  `// playback/``PlaybackSessionCallback.kt``  (service side)` ` class  ``PlaybackSessionCallback``  @Inject constructor( ` `   private  ``val``  library:  ``LibraryRepository``,` `   @ServiceScope private  ``val``  scope:  ``CoroutineScope` ` ) :  ``MediaSession.Callback``  { `  `   override fun  ``onAddMediaItems``(` `    ``mediaSession`` :  ``MediaSession`` , controller:  ``MediaSession.ControllerInfo`` ,  ``mediaItems``: List<``MediaItem``>` `   ):  ``ListenableFuture``<List<``MediaItem`` >> =  ``scope.future``  {   //  ``kotlinx``-coroutines-guava` `    ``mediaItems.mapNotNull``  { item -> ` `      ``val``  id =  ``item.mediaId.toLongOrNull`` () ?:  ``return@mapNotNull``  null ` `      ``library.getTrack``(id)?.``toMediaItem``()                 // URI comes from our own database` `    }` `  }` `}`

- If the mediaId is unknown (track deleted since the list was shown), it is dropped silently; the UI re-syncs from Room.

- Keep the mapper in one file; mapping drift between UI and service is a classic source of "plays but shows no title" bugs.

- Artwork: setArtworkUri is enough for the UI, but the notification (Phase 4) needs a loader that works with the app's artwork pipeline; see P4-D.

**P2-D  Playback** **state model**

`@Immutable` ` data class  ``PlaybackState``(` `  ``val``  status: Status =  ``Status.Idle``,` `  ``val``   ``isPlaying`` : Boolean =  ``false,   ``       // actually producing sound` `  ``val``   ``playWhenReady`` : Boolean =  ``false,   ``   // user intent (true while buffering too)` `  ``val``   ``currentIndex`` : Int =  ``C.INDEX``_UNSET,` `  ``val``   ``queueSize``: Int = 0,` `  ``val``   ``repeatMode`` :  ``RepeatMode``  =  ``RepeatMode.Off``,` `  ``val``   ``shuffleEnabled``: Boolean = false,` `  ``val``   ``canSkipNext``: Boolean = false,` `  ``val``   ``canSkipPrevious``: Boolean = false,` `  ``val``  error:  ``PlaybackError``? = null` ` )  `` {  ``enum``  class Status  ``{ Idle`` , Buffering, Ready,  ``Ended }``  } `  `// Changes 4 times per second while playing, so it is a SEPARATE flow:` `@Immutable` ` data class  ``PositionState``(``val``   ``positionMs`` : Long = 0,  ``val``   ``bufferedMs`` : Long = 0,  ``val``   ``durationMs``: Long = 0)`  `enum``  class  ``RepeatMode``   ``{ Off`` , One,  ``All }` ` sealed interface  ``PlaybackError``   ``{ data``  class  ``TrackUnplayable``(``val``   ``trackId``: Long?``) :``   ``PlaybackError`` ; data object  ``Generic :``   ``PlaybackError``  } `

- **isPlaying** **vs** **playWhenReady:** use isPlaying for the play/pause icon animation and playWhenReady for the user's intent. Showing "pause" while buffering after a seek is correct because playWhenReady is true.

- **Position is a separate** **StateFlow.** If it lived inside PlaybackState, every screen observing "is playing" would recompose four times per second. Only the seek bar collects PositionState.

- Status mapping: Player.STATE_IDLE -> Idle, STATE_BUFFERING -> Buffering, STATE_READY -> Ready, STATE_ENDED -> Ended.

- Map repeat modes: Player.REPEAT_MODE_OFF / ONE / ALL to the app enum in one place.

**P2-E**  **PlayerController** **interface and** **MediaController** **implementation**

` interface  ``PlayerController``  { ` `  ``val``  state:  ``StateFlow``<``PlaybackState``>` `  ``val``  position:  ``StateFlow``<``PositionState``>` `  ``val``   ``currentTrack`` :  ``StateFlow``<Track?>` `  ``val``  queue:  ``StateFlow``<List<Track>>` `   fun  ``play(`` tracks: List<Track>,  ``startIndex`` : Int,  ``startPositionMs``: Long = 0L)` `   fun  ``togglePlayPause``(``)` `   fun  ``next(``)` `   fun  ``previous(``)` `   fun  ``seekTo``(``positionMs``: Long)` `   fun  ``setRepeatMode``(`` mode:  ``RepeatMode``)` `   fun  ``setShuffleEnabled``(``enabled: Boolean)` `}`

`@Singleton` ` class  ``MediaControllerPlayerController``  @Inject  ``constructor(` `   @ApplicationContext private  ``val``   ``ctx``: Context,` `   @ApplicationScope private  ``val``  scope:  ``CoroutineScope``       // must run on  ``Dispatchers.Main.immediate` `) :``   ``PlayerController``  { `  `   private  ``val``  _state =  ``MutableStateFlow``(``PlaybackState``(``))` `   private  ``val``  _position =  ``MutableStateFlow``(``PositionState``(``))` `   private  ``val``  _track =  ``MutableStateFlow``<Track?>(null)` `   private var controller:  ``MediaController``? = null` `   private var  ``tickJob``: Job? = null` `   override  ``val``  state = _ ``state.asStateFlow``()` `   override  ``val``  position = _ ``position.asStateFlow``()` `   override  ``val``   ``currentTrack``  = _ ``track.asStateFlow``()`  `  ``init``  {  ``scope.launch``  { connect() } } `  `  private suspend fun connect() {` `    ``val``  token =  ``SessionToken``(``ctx`` ,  ``ComponentName``(``ctx`` ,  ``PlaybackService``::class.java))` `    ``val``  c =  ``MediaController.Builder``(``ctx``, token).``buildAsync``().await()   // coroutines-guava` `    ``c.addListener``(listener)` `    controller = c` `    ``publishAll``(c)` `  }`  `   private  ``val``  listener = object :  ``Player.Listener``  { ` `     override fun  ``onEvents`` (player: Player, events:  ``Player.Events``) {      // batched callbacks` `      if (``events.containsAny``(` `          ``Player.EVENT_PLAYBACK_STATE_CHANGED`` ,  ``Player.EVENT_PLAY_WHEN_READY_CHANGED``,` `          ``Player.EVENT_IS_PLAYING_CHANGED`` ,  ``Player.EVENT_MEDIA_ITEM_TRANSITION``,` `          ``Player.EVENT_TIMELINE_CHANGED`` ,  ``Player.EVENT_REPEAT_MODE_CHANGED``,` `          ``Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED`` ,  ``Player.EVENT_AVAILABLE_COMMANDS_CHANGED`` ))  ``publishAll``(player)` `      if (``events.contains``(``Player.EVENT_POSITION_DISCONTINUITY`` ))  ``publishPosition``(player)` `    }` `  }`  `   private fun  ``publishAll``(p: Player) {` `    _``state.value``  =  ``p.toPlaybackState``()` `    _``track.value``  = p. ``currentMediaItem``?.``toTrackOrNull``()` `    ``publishPosition``(p)` `    ``tickJob``?.cancel()` `    if (``p.isPlaying`` )  ``tickJob``  =  ``scope.launch``  {        // tick only while sound is playing ` `      while (``isActive`` ) {  ``publishPosition`` (p); delay(POSITION_TICK_MS) }   // 250  ``ms` `    }` `  }` `   private fun  ``publishPosition``(p: Player) {` `    _``position.value``  =  ``PositionState``(``p.currentPosition.coerceAtLeast`` (0),  ``p.bufferedPosition`` ,  ``p.duration.coerceAtLeast``(0))` `  }`  `   override fun play(tracks: List<Track>,  ``startIndex`` : Int,  ``startPositionMs``: Long) {` `    ``val``  c = controller ?: return ` `    ``c.setMediaItems``(``tracks.map``  {  ``it.toMediaItem`` () },  ``startIndex`` ,  ``startPositionMs``)` `    ``c.prepare`` ();  ``c.play``()` `  }` `   override fun  ``togglePlayPause`` () {  ``controller?.let``  { if ( ``it.isPlaying`` )  ``it.pause`` () else  ``it.play``() } }` `  override fun next() { controller?.``seekToNextMediaItem``() }` `  override fun previous() { controller?.``seekToPreviousMediaItem``() }   // restart-or-previous rule applies` `   override fun  ``seekTo``(``positionMs``: Long) { controller?.``seekTo``(``positionMs``) }` `   //  ``setRepeatMode``  /  ``setShuffleEnabled``  map the  ``enum``  to Player constants (Phase 5 adds queue logic) ` `}`

- onEvents is preferred over many individual callbacks: Media3 delivers all changes of one message together, so the state is published once and never half-updated.

- Never poll in the UI. The ticker lives in the controller and runs only while isPlaying; it stops by itself when paused, so the app uses no CPU in the background.

- Reconnection: if the service dies, the MediaController is released by the framework. Handle onDisconnected in a MediaController.Listener by rebuilding the controller (with a short delay) so the UI recovers after a crash.

- Release the controller (MediaController.releaseFuture) only if the app has a defined shutdown point; for an application singleton it lives for the process lifetime.

- Do not call controller methods before connect() finishes; the null-check above makes early taps a no-op. Optionally queue the last command and replay it after connect for cold-start taps from a widget.

**P2-F  Service** **skeleton required in Phase 2**

`@AndroidEntryPoint` ` class  ``PlaybackService``  : ``   ``MediaSessionService``(``) {` `   @Inject  ``lateinit``  var  ``sessionCallback`` :  ``PlaybackSessionCallback` `   private var session:  ``MediaSession``? = null`  `   override fun  ``onCreate``(``) {` `    ``super.onCreate``()` `    ``val``  player =  ``buildPlayer``().also``   `` {  ``it``.addListener``(``errorSkipListener``(it)``) }` `     session =  ``MediaSession.Builder``(this, player)` `    ``  .``setCallback``(``sessionCallback``)` `    ``  .``setSessionActivity``(``mainActivityPendingIntent`` ())    ``// tap on notification opens the app` `    ``  .build``()` `  }` `   override fun  ``onGetSession``(``controllerInfo`` :  ``MediaSession.ControllerInfo`` ):  ``MediaSession``? = session` `   override fun  ``onDestroy``(``) {` `    ``session?.``run``   `` {  ``player``.``release``(`` );  ``release() }` `    session = null` `    ``super.onDestroy``()` `  }` `}`

**P2-G  Error** **handling and unplayable tracks**

` private fun  ``errorSkipListener`` (player:  ``ExoPlayer`` ) = object :  ``Player.Listener``  { ` `   override fun  ``onPlayerError`` (error:  ``PlaybackException``) {` `    when (``error.errorCode``) {` `      ``PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND``,` `      ``PlaybackException.ERROR_CODE_IO_NO_PERMISSION``,` `      ``PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED``,` `      ``PlaybackException.ERROR_CODE_DECODER_INIT_FAILED``,` `      ``PlaybackException.ERROR_CODE_DECODING_FAILED``  ->  ``skipBadItem``()` `       else -> {  ``player.prepare``() }          // transient problem: retry the same item once` `    }` `  }` `   private fun  ``skipBadItem``() {` `    ``val``   ``badId``  = player. ``currentMediaItem``?.``mediaId` `    if (``player.hasNextMediaItem`` ()) {  ``player.seekToNextMediaItem`` ();  ``player.prepare`` ();  ``player.play``() }` `     else  ``player.stop``()` `     // report  ``badId``  to the library layer so the row can be flagged / removed on the next scan ` `  }` `}`

- After an error ExoPlayer is in STATE_IDLE; prepare() is required to continue. Forgetting it is the most common "player stuck after error" bug.

- Limit automatic skipping to avoid a loop over a queue of 50 broken files: count consecutive errors and stop after 3, then publish PlaybackError.Generic to the UI.

- The UI shows a one-time snackbar ("Skipped an unplayable track"), never a blocking dialog.

**P2-H  Playback** **behaviour rules (write these into tests)**

- Tapping a track in a list calls play(listOfVisibleTracks, indexOfTapped): the visible list becomes the queue, so next/previous follow list order.

- Pressing play when the queue is empty does nothing visible (no crash). Pressing play at STATE_ENDED restarts the queue from the first item (seekTo(0, 0) then play).

- Skipping next on the last item with repeat Off ends playback; with repeat All it wraps to item 0.

- Seeking is clamped to [0, duration]. While duration is C.TIME_UNSET (not yet known), the seek bar is disabled.

- A phone call (focus loss transient) pauses and auto-resumes after the call; a permanent focus loss (another music app starts) pauses and does NOT auto-resume.

- Unplugging headphones pauses and does not auto-resume when they are plugged back in.

- Rotating the screen or leaving the app never interrupts playback because the player lives in the service.

**P2-I  Edge** **cases**

- Service starts but the controller connects late (cold start from a widget): commands are queued or ignored without crashing.

- A file is deleted while queued: the error handler skips it; the next scan removes it from Room.

- Very short tracks (under 2 s): the next-item pre-buffer must not break gapless; do not lower bufferForPlaybackMs below 500 ms.

- VBR MP3 without a Xing header: duration may be estimated; the seek bar must tolerate a duration that changes after start.

- Files with 24-bit or 96 kHz audio: supported by ExoPlayer; offload may not apply and the player falls back silently.

- Process death while playing: the system restarts nothing automatically; resumption is Phase 5.3 and Phase 4.2 (onPlaybackResumption).

- Multiple controllers (app UI, notification, Bluetooth) issue conflicting commands: the session serialises them on the player thread; last command wins.

**P2-J  Test** **plan**

- **Unit:** Player.toPlaybackState() mapper (all status, repeat and shuffle combinations); Track.toMediaItem() and back; the error-skip decision logic extracted into a pure function (consecutive error counter).

- **Controller with a fake Player:** use Media3 test utilities (media3-test-utils, TestPlayer / FakePlayer) or a hand-written ForwardingPlayer to emit events, and assert the sequence of PlaybackState values with Turbine. Assert that the position ticker stops when isPlaying becomes false (use TestDispatcher virtual time).

- **Instrumented (real device or emulator):** bind to PlaybackService with a MediaController, play a 5-second sample file from androidTest assets, assert STATE_READY then STATE_ENDED; seek to the middle and assert position; request an unknown mediaId and assert it is ignored; play a corrupt file and assert the next item plays.

- **Audio focus test:** request focus from the test through AudioManager with a conflicting AudioFocusRequest and assert the player pauses; abandon and assert it resumes for a transient request only.

- **Manual checklist:** lock screen playback, screen rotation, Bluetooth headset play/pause, unplug headphones, incoming call, start another music app, kill the app from recents while playing (behaviour is defined in Phase 4).

**P2-K  Atomic** **commit roadmap for Phase 2**

- chore(deps): add kotlinx-coroutines-guava and media3-test-utils

- feat(playback): add PlaybackService with ExoPlayer, audio attributes, focus and noisy handling

- feat(playback): add MediaItem mapper and session callback that resolves items from Room

- feat(playback): add PlaybackState, PositionState and PlayerController interface

- feat(playback): implement MediaController-based PlayerController with position ticker

- feat(playback): add error-skip listener and consecutive error guard

- feat(ui): tap a track in the library list to start playback

- test(playback): add mapper, controller and instrumented playback tests

**P2-L  Acceptance** **criteria**

- Tapping any song starts audio within 500 ms on a mid-range device and the library list highlights nothing yet (UI is Phase 3).

- Play, pause, next, previous (restart rule), seek and repeat/shuffle toggles work and are reflected in state within one frame.

- Audio continues with the screen off and after the UI is swiped away to a different screen; it stops only through an explicit pause or when the queue ends.

- A phone call pauses playback and resumes it afterwards; unplugging headphones pauses it.

- A corrupt or deleted file is skipped automatically with no crash and no stuck state.

- Gapless: an album known to be gapless (for example a live album) plays with no audible gap between tracks.

- All unit tests pass and the instrumented playback test passes on API 26 and on API 34 or higher.

**Phase 3: Modern UI with Material 3 Expressive Design**

- **3.1 Now Playing Sheet,** **AnchoredDraggable** **Architecture & Motion Constraints:** Build a dual-state (Collapsed 64.dp mini-player to Expanded full-screen player) layout utilizing Jetpack Compose AnchoredDraggableState<DragValue> with DraggableAnchors. Map swipe velocity and gesture progress using Modifier.offset { IntOffset(0, state.requireOffset().roundToInt()) }. Interpolate album art dimensions dynamically from 48.dp to 320.dp, corner radiuses from 8.dp to 28.dp, and dynamic control alpha parameters derived directly from real-time drag fraction computations.

- **3.2 Material 3 Expressive Spring Physics & Vector Icon Morphing:** Configure micro-interaction animation specs using spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow). Bind touch state feeds to graphicsLayer { scaleX = animatedScale; scaleY = animatedScale } on play/pause and skip controls to provide physical haptic spring feedback. Implement seamless play-to-pause icon morphing using AnimatedVectorDrawable and rememberAnimatedVectorPainter.

- **3.3 Custom Canvas Audio Waveform Visualizer & FFT Math Render Engine:** Process 64-band Fast Fourier Transform (FFT) frequency magnitudes or amplitude PCM arrays into smooth curves using Path.cubicTo() cubic Bezier nodes rendered on Compose Canvas via DrawScope.drawPath(). Apply dynamic linear gradients (Brush.verticalGradient) and synchronize frame rendering at 60fps/120fps using withFrameNanos. Implement drag-to-seek gesture detection directly across the visualizer canvas via pointerInput touch tracking.

- **3.4 Asynchronous Palette Extraction & WCAG Contrast Pipeline:** Intercept loaded album bitmap targets using Coil's SuccessResult listener. Process bitmap swatches on Dispatchers.Default with AndroidX Palette.Builder to extract dominant, vibrant, and muted swatches. Calculate contrast ratios dynamically using ColorUtils.calculateContrast() to guarantee WCAG AA compliance (contrast ratio >= 4.5:1) for title and control typography against multi-stop background gradients.

- **3.5 Navigation Architecture &** **Recomposition-Optimized Lazy Grids:** Structure main application views using Material 3 Expressive PrimaryTabRow and HorizontalPager. Render track lists with LazyColumn and album collections using LazyVerticalGrid(GridCells.Adaptive(minSize = 160.dp)). Enforce zero-recomposition lag by wrapping UI models in @Immutable data classes, setting explicit item keys (key = { it.id }), and leveraging lambda State readings for scroll handlers.

- **3.6 Dynamic Album-Art Theme Engine (whole-app colour follows the current song):** Extract a seed colour from the current track's album art, derive a complete Material 3 ColorScheme from it, and animate the entire app theme (mini-player, Now Playing screen, backgrounds, sliders, buttons, visualizer, lyrics highlight) to the new colours on every track change. Details in the section "Phase 3 – Album-Art Theming Deep Dive" below.

- **3.7** **Atomic Git Commit Roadmap for Phase 3:** • feat(ui): add AnchoredDraggable NowPlayingSheet scaffold and motion state • feat(ui): implement Material 3 Expressive bouncy spring physics and icon morphing • feat(ui): render FFT custom Canvas audio visualizer with cubic Bezier paths • feat(ui): integrate Palette background dynamic gradient engine with WCAG check • perf(ui): optimize LazyGrid item keying and immutable UI state recomposition

**Phase 3 – UI Technical Deep Dive (items 3.1 to 3.5)**

**Goal / story:** the app looks and feels finished. The library is browsable in tabs, the user taps a song, a mini-player appears at the bottom, drags up into a full Now Playing screen with big artwork, a spring-animated play button, a seek bar and a live audio visualizer. Colours come from the album art (see the theming deep dive after this section). Phases 1 and 2 supply the data and playback state; Phase 3 only consumes them through ViewModels.

**Prerequisites:** Phase 2 PlayerController (state, position, currentTrack), Phase 1 repositories, Coil with the AlbumArt fetcher (P1-D.5), Navigation Compose with type-safe routes, Material 3 (and the Expressive APIs when stable in the pinned Compose BOM). Compose Material 3 Expressive classes are marked experimental in some versions; wrap them per Section 0.2 and verify names against the pinned version.

**U-A  Screen** **map, navigation and layouts**

` // Type-safe routes (Navigation 2.8+ with  ``kotlinx.serialization``)` ` @Serializable data object  ``LibraryRoute` ` @Serializable data class  ``AlbumRoute``(``val``   ``albumId``: Long)` ` @Serializable data class  ``ArtistRoute``(``val``   ``artistId``: Long)` ` @Serializable data class  ``PlaylistRoute``(``val``   ``playlistId``: Long)` ` @Serializable data object  ``EqualizerRoute``      // Phase 6` ` @Serializable data object  ``SettingsRoute`  ` @Composable fun  ``AppRoot``() {` `  ``val``  nav =  ``rememberNavController``()` `  Box(``Modifier.fillMaxSize``()) {` `    ``NavHost`` (nav,  ``startDestination``  =  ``LibraryRoute``) {` `      composable<``LibraryRoute`` > {  ``LibraryScreen``(``onAlbum``  = {  ``nav.navigate``(``AlbumRoute``(it)) }, ...) }` `      composable<``AlbumRoute`` > {  ``AlbumScreen``(``onBack``  = nav:: ``popBackStack``) }` `      composable<``SettingsRoute`` > {  ``SettingsScreen``() }` `    }` `    ``NowPlayingSheet``(``Modifier.align``(``Alignment.BottomCenter``))   // overlay above every destination` `  }` `}`

`LIBRARY SCREEN                         NOW PLAYING - COLLAPSED (mini, 64dp)` `+-------------------------------+      +--------------------------------------+` `| Music            [search][..] |      | [art 48] Title        [play] [next] |` ` |  ``Songs|Albums|Artists|Playlists``|      |          Artist                      |` `|-------------------------------|      | ====progress (2dp)================== |` `| [art] Song title        3:41  |      +--------------------------------------+` `| [art] Song title        4:02  |` ` | ...  ``LazyColumn``  / Grid ...     |      NOW PLAYING - EXPANDED (full screen) ` `|                               |      +--------------------------------------+` `+--[mini-player 64dp]-----------+      | [v collapse]        Queue   [menu]  |` `                                       |        [   artwork 320dp   ]         |` `                                       |        Title (headline)              |` `                                       |        Artist - Album                |` `                                       | ~~~~ visualizer (canvas, 96dp) ~~~~  |` `                                       | 1:12 ======o=============== 3:41     |` `                                       |  [shuffle] [``prev``] [PLAY] [next] [``rpt``]|` `                                       |  [``favorite``]   [lyrics]  [equalizer]  |` `                                       +--------------------------------------+`

- The Now Playing sheet is an overlay in AppRoot, not a navigation destination. That way it persists across navigation and the back stack is not polluted. Back press: if the sheet is expanded, collapse it first (BackHandler), otherwise pop the NavHost.

- Content under the mini-player needs bottom padding: mini-player height (64dp) plus the navigation bar inset, applied as contentPadding to every LazyColumn/LazyVerticalGrid. When no track is loaded the mini-player is hidden and the padding is zero.

- Edge-to-edge: enableEdgeToEdge() in MainActivity, Scaffold with WindowInsets, and the expanded sheet draws behind the status bar with its content padded by safeDrawing insets.

- Large screens and foldables: use WindowSizeClass. Compact: layout above. Medium/Expanded: the expanded Now Playing becomes two columns (artwork left, controls and lyrics/queue right) and the library uses a navigation rail instead of top tabs. Keep layout decisions in one place (a rememberAppLayout() helper).

- Settings screen sections: Theme (album art, system, static), Playback (offload, gapless, crossfade later), Library (minimum duration, rescan), Visualizer, About.

**U-B  UI** **state models and** **ViewModels**

` @Immutable data class  ``NowPlayingUiState``(` `  ``val``   ``hasTrack``: Boolean = false,` `  ``val``  title: String = "",  ``val``  artist: String = "",  ``val``  album: String = "", ` `  ``val``  art:  ``AlbumArt``? = null,` `  ``val``   ``isPlaying``: Boolean = false,` `  ``val``   ``isBuffering``: Boolean = false,` `  ``val``   ``canSkipNext`` : Boolean = false,  ``val``   ``canSkipPrevious``: Boolean = false,` `  ``val``   ``repeatMode`` :  ``RepeatMode``  =  ``RepeatMode.Off`` ,  ``val``   ``shuffleEnabled``: Boolean = false,` `  ``val``   ``isFavorite``: Boolean = false` `)`  ` @Immutable data class  ``SeekUiState``(``val``   ``positionMs`` : Long = 0,  ``val``   ``durationMs`` : Long = 0,  ``val``   ``bufferedMs``: Long = 0) {` `  ``val``  fraction: Float get() = if ( ``durationMs``  > 0) ( ``positionMs.toFloat`` () /  ``durationMs``).``coerceIn``(0f, 1f) else 0f` `  ``val``   ``positionText`` : String get() =  ``formatTime``(``positionMs`` )     // formatted in the  ``ViewModel``  mapping, not per frame ` `}`  `@HiltViewModel` ` class  ``NowPlayingViewModel``  @Inject constructor( ` `   private  ``val``  player:  ``PlayerController`` , private  ``val``   ``favorites`` :  ``FavoritesRepository` ` ) :  ``ViewModel``() {` `  ``val``   ``ui`` :  ``StateFlow``<``NowPlayingUiState``> = combine(``player.state`` ,  ``player.currentTrack`` ,  ``favorites.observeIds`` ()) { st, t,  ``favIds``  -> ` `    ``NowPlayingUiState``(``hasTrack``  = t != null, title = t?. ``title.orEmpty``(), artist = t?.``artistName.orEmpty``(),` `      album = t?.``albumTitle.orEmpty``(), art = t?.``toAlbumArt`` (),  ``isPlaying``  =  ``st.isPlaying``,` `      ``isBuffering``  =  ``st.status``  ==  ``PlaybackState.Status.Buffering`` ,  ``canSkipNext``  =  ``st.canSkipNext``,` `      ``canSkipPrevious``  =  ``st.canSkipPrevious`` ,  ``repeatMode``  =  ``st.repeatMode`` ,  ``shuffleEnabled``  =  ``st.shuffleEnabled``,` `      ``isFavorite``  = t?.id in  ``favIds``)` `  }.``stateIn``(``viewModelScope`` ,  ``SharingStarted.WhileSubscribed`` (5_000),  ``NowPlayingUiState``())`  `  ``val``  seek:  ``StateFlow``<``SeekUiState`` > =  ``player.position` `     .map {  ``SeekUiState``(``it.positionMs`` ,  ``it.durationMs`` ,  ``it.bufferedMs``) }` `    .``stateIn``(``viewModelScope`` ,  ``SharingStarted.WhileSubscribed`` (5_000),  ``SeekUiState``())`  `   fun  ``onPlayPause`` () =  ``player.togglePlayPause``()` `   fun  ``onNext`` () =  ``player.next`` ();  fun  ``onPrevious`` () =  ``player.previous``()` `   fun  ``onSeekFinished`` (fraction: Float) =  ``player.seekTo`` ((fraction *  ``seek.value.durationMs``).``toLong``())` `}`

- Two separate flows (ui and seek) are mandatory: the seek flow changes four times a second; the ui flow only on real changes. Only the seek bar and the time labels collect seek.

- The sheet drag fraction is pure UI state (not in the ViewModel) because it is derived from gestures and must stay on the main thread at frame rate.

- Library state follows Section 0.4: LibraryUiState (Loading, Content, Empty, Error). The Content case carries immutable UI models (TrackUiModel with precomputed durationText and subtitle) built in the ViewModel on the default dispatcher.

**U-C  3.1** **Now Playing sheet with** **AnchoredDraggable**

The sheet has two anchors. Collapsed puts the sheet top at (screen height minus mini-player height); Expanded puts it at 0. A single fraction (0 = collapsed, 1 = expanded) is derived from the drag offset and drives every size, position and alpha, so the mini-player and full player are one composable, not two screens cross-faded.

`enum``  class  ``SheetValue``  { Collapsed, Expanded } `  `@Composable` ` fun  ``NowPlayingSheet`` (modifier: Modifier = Modifier,  ``vm`` :  ``NowPlayingViewModel``  =  ``hiltViewModel``()) {` `  ``val``   ``ui``  by  ``vm.ui.collectAsStateWithLifecycle``()` `  if (!``ui.hasTrack``) return` `  ``val``  density =  ``LocalDensity.current` `  ``val``   ``miniHeight``  = 64.dp ` `  ``BoxWithConstraints``(``modifier.fillMaxSize``()) {` `    ``val``   ``heightPx``  = with(density) {  ``maxHeight.toPx``() }` `    ``val``   ``miniPx``  = with(density) {  ``miniHeight.toPx``() }` `    ``val``   ``navBarPx``  =  ``WindowInsets.navigationBars.getBottom``(density).``toFloat``()` `    ``val``   ``collapsedOffset``  =  ``heightPx``  -  ``miniPx``  -  ``navBarPx`  `    ``val``  state = remember {  ``AnchoredDraggableState``(``initialValue``  =  ``SheetValue.Collapsed``) }` `    ``SideEffect``  {                                    // anchors depend on measured size ` `      ``state.updateAnchors``(``DraggableAnchors``  { ` `        ``SheetValue.Collapsed``  at  ``collapsedOffset` `        ``SheetValue.Expanded``  at 0f ` `      })` `    }` `    ``val``  fraction by remember {  ``derivedStateOf``  { ` `      ``val``  off =  ``state.offset.takeUnless``  {  ``it.isNaN`` () } ?:  ``collapsedOffset` `       (1f - off /  ``collapsedOffset``).``coerceIn``(0f, 1f)` `    } }` `    ``val``  scope =  ``rememberCoroutineScope``()` `    ``BackHandler`` (enabled =  ``state.currentValue``  ==  ``SheetValue.Expanded`` ) {  ``scope.launch``  {  ``state.animateTo``(``SheetValue.Collapsed``) } }`  `    Surface(` `      modifier = Modifier` `         .offset {  ``IntOffset``(0, (``state.offset.takeUnless``  {  ``it.isNaN`` () } ?:  ``collapsedOffset``).``roundToInt``()) }` `        .``fillMaxWidth``().height(``maxHeight``)` `        .``anchoredDraggable`` (state,  ``Orientation.Vertical``)` `         .clickable(enabled =  ``state.currentValue``  ==  ``SheetValue.Collapsed``) {` `          ``scope.launch``  {  ``state.animateTo``(``SheetValue.Expanded``) } },` `      ``color``  =  ``MaterialTheme.colorScheme.surfaceContainerHigh``,` `       shape =  ``RoundedCornerShape``(``topStart``  = lerp(0.dp, 28.dp, 1f - fraction),  ``topEnd``  = lerp(0.dp, 28.dp, 1f - fraction)) ` `    ) {` `      ``NowPlayingContent``(``ui``  =  ``ui`` ,  ``fractionProvider``  = { fraction },  ``vm``  =  ``vm``)` `    }` `  }` `}`

- **API note:** AnchoredDraggable changed between Compose Foundation 1.6 and 1.7 (anchors are set with updateAnchors, thresholds and fling behaviour moved to anchoredDraggable parameters and AnchoredDraggableDefaults). The code shows the current shape; if a name does not compile, check the foundation version in the BOM and adapt in this one file.

- **Read the offset late:** the offset is read inside Modifier.offset { } and the fraction is passed as a lambda (fractionProvider) so dragging only re-runs layout and draw, never recomposes the whole player.

- **Snapping:** release velocity decides the target. Use a positional threshold of 0.5 of the distance and a velocity threshold of about 125 dp/s so a quick flick works. Settle with the expressive spring from U-D, not a tween.

- **Initial state:** restore the expanded/collapsed state through rememberSaveable (or the ViewModel) so rotation does not collapse the sheet.

- **Nested scroll:** inside the expanded sheet, the queue list scrolls; use nestedScroll(state.nestedScrollConnection)-style handling so dragging down at the list top collapses the sheet.

- **Status bar:** when fraction passes 0.6, switch status bar icon colour to match the sheet colour.

- **Accessibility:** expose custom semantics actions "Expand player" and "Collapse player" (Modifier.semantics { customActions }), because swipe gestures are unavailable to TalkBack users, and announce the state change.

**Morphing layout:** one artwork composable whose size, position and corner radius are interpolated from the same fraction. Sizes cannot be lambdas, so use the layout modifier and read the fraction there.

`@Composable` ` fun  ``MorphingArtwork`` (art:  ``AlbumArt`` ?,  ``fractionProvider``: () -> Float, modifier: Modifier = Modifier) {` `  ``AsyncImage``(` `     model = art,  ``contentDescription``  = null,  ``contentScale``  =  ``ContentScale.Crop``,` `    modifier = modifier` `      .layout { measurable, constraints ->` `        ``val``  f =  ``fractionProvider``()` `        ``val``  size = lerp(48.dp, 320.dp, f). ``roundToPx``()` `        ``val``  placeable =  ``measurable.measure``(``Constraints.fixed``(size, size))` `        ``val``  x = lerp(8.dp.toPx(), ( ``constraints.maxWidth``  - size) / 2f, f). ``roundToInt``()` `        ``val``  y = lerp(8.dp.toPx(), 96.dp.toPx(), f). ``roundToInt``()` `        layout(``constraints.maxWidth`` ,  ``constraints.maxHeight`` ) {  ``placeable.place``(x, y) }` `      }` `      .``graphicsLayer``  { shape =  ``RoundedCornerShape`` (lerp(8.dp, 28.dp,  ``fractionProvider``())); clip = true }` `  )` `}`  ` // Cross-fading control groups, also driven by the fraction (read inside  ``graphicsLayer``):` `MiniControls``(``Modifier.graphicsLayer``  { alpha = (1f -  ``fractionProvider``() * 2f).``coerceIn``(0f, 1f) })` `ExpandedControls``(``Modifier.graphicsLayer``  { alpha = (( ``fractionProvider``() - 0.5f) * 2f).``coerceIn``(0f, 1f) })`

- lerp for Dp and Float comes from androidx.compose.ui.unit and androidx.compose.ui.util.

- Disable touch on the hidden control group (alpha 0 still receives clicks): wrap with pointerInput enabled only while its alpha is above 0.5.

- Load artwork at 512 px once; scaling happens on the GPU through layout size, so there is no reload during the drag.

**Phase 3 – Album-Art Theming Deep Dive (dynamic colour from the song cover)**

**Requirement:** the colour theme of the music player always matches the album image of the song that is playing. When the track changes, the colours cross-fade smoothly; when no art exists, a neutral fallback theme is used. The user can disable this in Settings (then the normal Material 3 / system dynamic theme applies).

**T-A  Pipeline** **overview**

- Player emits a new MediaItem (onMediaItemTransition) so the UI layer knows the current albumId / art URI.

- ArtworkThemeRepository loads a small bitmap (max 128 x 128 px is enough for colour work) through the same Coil request / cache used by the UI. Never process the full-size bitmap.

- Palette.from(bitmap).maximumColorCount(24).generate() on Dispatchers.Default selects a seed colour.

- A ColorSchemeFactory turns the seed into a light or dark Material 3 ColorScheme (all roles: primary, onPrimary, primaryContainer, secondary, tertiary, surface, surfaceContainer*, onSurface, outline ...).

- The result is cached in an LruCache keyed by albumId so scrolling back or repeating a track costs nothing.

- ThemeViewModel exposes the seed colour as a StateFlow<Int>. MusicTheme builds the ColorScheme from it, animates every colour role to the new value with animateColorAsState and wraps MaterialExpressiveTheme / MaterialTheme.

**T-B  Seed** **colour selection with Palette**

` data class  ``ArtColors``(``val``  seed: Int,  ``val``   ``isDarkArt``: Boolean)`  ` suspend fun  ``extractSeed``(`` bitmap: Bitmap):  ``ArtColors``  =  ``withContext``(``Dispatchers.Default``) {` `  ``val``  p =  ``Palette.from``(bitmap``).``maximumColorCount``(24``).generate``()` `  // Preference order: vivid first, then dominant, then muted. Skip near-grey seeds.` `  ``val``  candidates =  ``listOfNotNull``(``p.vibrantSwatch`` ,  ``p.dominantSwatch`` ,  ``p.lightVibrantSwatch``,` `                                 ``p.darkVibrantSwatch`` ,  ``p.mutedSwatch``)` `  ``val``  best =  ``candidates.firstOrNull``  {  ``hslSaturation``(``it.rgb`` ) > 0.20f } ?:  ``p.dominantSwatch` `  ``val``  seed = best?. ``rgb``  ?: FALLBACK_SEED   // e.g. 0xFF6750A4 ` `  ``ArtColors`` (seed,  ``isDarkArt``  =  ``ColorUtils.calculateLuminance``(seed) < 0.35)` `}`  ` fun  ``hslSaturation``(``argb``: Int): Float {` `  ``val``   ``hsl``  =  ``FloatArray`` (3);  ``ColorUtils.colorToHSL``(``argb`` ,  ``hsl`` ); return  ``hsl``[1]` `}`

- Palette lives in androidx.palette:palette-ktx; add it to the version catalog (already listed as palette).

- Use a RGB/size-limited bitmap: Coil request with .size(128).allowHardware(false). Palette cannot read hardware bitmaps.

- Why skip low-saturation seeds: black-and-white or grey covers would give a lifeless grey theme. If every swatch is grey, use the fallback seed or a neutral scheme intentionally (a grey theme is acceptable for monochrome art, but do not pick a random colour).

- Very bright seeds (e.g. pure yellow) need their tone adjusted in the factory so text stays readable; see T-C.

**T-C  Building** **a Material 3** **ColorScheme** **from the seed**

There are two valid approaches. **Recommended (zero extra dependency risk):** derive tonal palettes yourself from the seed using HSL tones. **Alternative:** use a Material Color Utilities based library (for example the third-party "material-kolor" library, which provides a dynamic colour scheme from a seed colour) after checking its current version and licence. Both produce the same kind of result; the manual approach is shown below because it is fully under your control.

`fun tone(``argb`` : Int, lightness: Float,  ``satScale`` : Float = 1f):  ``Color``  { ` `  ``val``   ``hsl``  =  ``FloatArray`` (3);  ``ColorUtils.colorToHSL``(``argb`` ,  ``hsl``)` `  ``hsl``[1] = (``hsl`` [1] *  ``satScale``).``coerceIn`` (0f, 1f);  ``hsl``[2] = lightness` `   return  ``Color``(``ColorUtils.HSLToColor``(``hsl``))` `}`  ` fun  ``schemeFromSeed`` (seed: Int, dark: Boolean):  ``ColorScheme``  { ` `   fun  ``hueShift``(``deg`` : Float): Int {  ``val``  h =  ``FloatArray`` (3);  ``ColorUtils.colorToHSL``(seed, h)` `     h[0] = (h[0] +  ``deg`` ) % 360f; return  ``ColorUtils.HSLToColor``(h) }` `  ``val``  secondary =  ``hueShift`` (30f);  ``val``  tertiary =  ``hueShift``(60f)` `   return if (dark)  ``darkColorScheme``(` `     primary = tone(seed, 0.80f),  ``onPrimary``  = tone(seed, 0.20f), ` `    ``primaryContainer``  = tone(seed, 0.30f),  ``onPrimaryContainer``  = tone(seed, 0.90f), ` `     secondary = tone(secondary, 0.80f, 0.6f),  ``onSecondary``  = tone(secondary, 0.20f, 0.6f), ` `    tertiary = tone(tertiary, 0.80f, 0.6f),` `    background = tone(seed, 0.08f, 0.35f), surface = tone(seed, 0.10f, 0.35f),` `    ``surfaceContainer``  = tone(seed, 0.14f, 0.35f),  ``surfaceContainerHigh``  = tone(seed, 0.18f, 0.35f), ` `    ``onSurface``  = tone(seed, 0.92f, 0.15f),  ``onSurfaceVariant``  = tone(seed, 0.78f, 0.20f), ` `    outline = tone(seed, 0.60f, 0.20f))` `   else  ``lightColorScheme``(` `     primary = tone(seed, 0.40f),  ``onPrimary``  =  ``Color.White``,` `    ``primaryContainer``  = tone(seed, 0.90f),  ``onPrimaryContainer``  = tone(seed, 0.10f), ` `    secondary = tone(secondary, 0.40f, 0.6f), tertiary = tone(tertiary, 0.40f, 0.6f),` `    background = tone(seed, 0.98f, 0.35f), surface = tone(seed, 0.98f, 0.35f),` `    ``surfaceContainer``  = tone(seed, 0.94f, 0.35f),  ``surfaceContainerHigh``  = tone(seed, 0.91f, 0.35f), ` `    ``onSurface``  = tone(seed, 0.10f, 0.15f),  ``onSurfaceVariant``  = tone(seed, 0.30f, 0.20f), ` `    outline = tone(seed, 0.50f, 0.20f))` `}`

- Dark vs light: follow the system setting (isSystemInDarkTheme()) unless the user picked a fixed mode in Settings. The Now Playing screen may force the dark variant for a cinematic look; this is a user setting, default "follow system".

- Tone numbers above are starting values. They give pairs (primary / onPrimary, container / onContainer) with a lightness gap of at least 0.4, which meets the WCAG 4.5:1 target for normal text in most cases.

- Safety net: after building the scheme, run a contrast check on every on-colour pair with ColorUtils.calculateContrast(). If a pair is below 4.5:1, push the foreground tone toward 0.98 (dark scheme) or 0.05 (light scheme) in steps of 0.05 until it passes. Unit test this with 20 sample seeds including pure yellow, pure blue, near-white and near-black.

- Never use the raw seed directly as a background behind text; always go through the tonal scheme.

**T-D  State** **holder, caching and the theme composable**

` @Immutable data class  ``ThemeState``(``val``  scheme:  ``ColorScheme`` ,  ``val``  seed: Int) `  `@HiltViewModel` ` class  ``ThemeViewModel``  @Inject constructor( ` `   private  ``val``  player:  ``PlayerController``,` `   private  ``val``  art:  ``ArtworkLoader``,          // returns a 128px Bitmap? for a track` `   private  ``val``  settings:  ``SettingsRepository` ` ) :  ``ViewModel``() {` `   private  ``val``  cache =  ``LruCache`` <Long, Int>(64)   //  ``albumId``  -> seed `  `  ``val``  seed:  ``StateFlow`` <Int> =  ``player.currentTrack` `    .``distinctUntilChangedBy``  { it?. ``albumId``  } ` `    .``mapLatest``  { t ->                          //  ``mapLatest``  cancels work when the track changes quickly ` `      if (t == null) FALLBACK_SEED` `      else cache[``t.albumId`` ] ?:  ``art.load`` (t, 128)?.let {  ``extractSeed``(it).seed }` `              ?.also {  ``cache.put``(``t.albumId``, it) } ?: FALLBACK_SEED }` `    .``stateIn``(``viewModelScope`` ,  ``SharingStarted.WhileSubscribed``(5000), FALLBACK_SEED)`  `  ``val``  enabled:  ``StateFlow`` <Boolean> =  ``settings.dynamicArtTheme.stateIn``(``viewModelScope``, Eagerly, true)` `}`

`@Composable` ` fun  ``MusicTheme``(``vm`` :  ``ThemeViewModel``  =  ``hiltViewModel``(), content: @Composable () -> Unit) {` `  ``val``  seed by  ``vm.seed.collectAsStateWithLifecycle``()` `  ``val``  enabled by  ``vm.enabled.collectAsStateWithLifecycle``()` `  ``val``  dark =  ``isSystemInDarkTheme``()` `  ``val``  target = remember(seed, dark, enabled) { ` `     if (enabled)  ``schemeFromSeed`` (seed, dark) else  ``defaultScheme``(dark)` `  }` `  ``val``  spec = tween< ``Color``>(``durationMillis``  = 600, easing =  ``FastOutSlowInEasing``)` `  ``val``  animated =  ``target.copy``(   // animate every role actually used by the UI` `     primary =  ``animateColorAsState``(``target.primary``, spec).value,` `    ``onPrimary``  =  ``animateColorAsState``(``target.onPrimary``, spec).value,` `    ``primaryContainer``  =  ``animateColorAsState``(``target.primaryContainer``, spec).value,` `    ``onPrimaryContainer``  =  ``animateColorAsState``(``target.onPrimaryContainer``, spec).value,` `     secondary =  ``animateColorAsState``(``target.secondary``, spec).value,` `     surface =  ``animateColorAsState``(``target.surface``, spec).value,` `    ``surfaceContainer``  =  ``animateColorAsState``(``target.surfaceContainer``, spec).value,` `    ``onSurface``  =  ``animateColorAsState``(``target.onSurface``, spec).value,` `     background =  ``animateColorAsState``(``target.background``, spec).value)` `  ``MaterialTheme``(``colorScheme``  = animated, typography =  ``AppTypography`` , shapes =  ``AppShapes``, content = content)` `}`

- If the app uses MaterialExpressiveTheme from the Material 3 Expressive artifact, pass the same animated colorScheme and the expressive motionScheme; the colour logic is identical.

- Only the roles used on screen need animateColorAsState; animating all 30+ roles every frame wastes recomposition. Keep the list above and add roles as screens need them.

- Cross-fade duration 500-700 ms. Do not animate when the change comes from a rapid skip burst: mapLatest plus a 150 ms debounce on the seed avoids colour flicker while the user taps Next repeatedly.

**T-E  Where** **the colour is used**

- **Now Playing screen:** background is a vertical gradient from surfaceContainerHigh (top) to surface (bottom) built from the animated scheme, plus a subtle radial glow of primary at 20% alpha behind the artwork. Artwork card elevation shadow uses primary at 30% alpha.

- **Mini-player:** container colour = primaryContainer, content = onPrimaryContainer, progress indicator = primary.

- **Controls:** play/pause FAB uses primary and onPrimary; slider active track = primary, inactive track = onSurface at 24% alpha.

- **Visualizer (3.3):** gradient brush from primary to tertiary.

- **Lyrics (Phase 7):** active line = primary, inactive lines = onSurface at 55% alpha.

- **Notification (Phase 4):** the system generates its own colours from the large icon artwork on Android 12+ media-style notifications; the app only has to supply a good artwork bitmap. Do not try to colour the notification manually.

- **Status bar / navigation bar:** make them transparent (edge-to-edge) and set light/dark icon appearance from the scheme luminance with WindowCompat.getInsetsController().isAppearanceLightStatusBars.

- **Library screens (tabs, lists, grids):** follow the same theme so the whole app changes with the song, as required. For list screens an optional setting "Theme only on Now Playing" limits the effect to the player.

**T-F  Edge** **cases**

- No artwork or decode failure: use the fallback seed (a calm purple/blue such as 0xFF6750A4) and the normal scheme; never throw.

- Very small or low-quality art: Palette can return few swatches; the saturation filter and fallback cover this.

- Same album, next track: the albumId-keyed cache returns instantly with no recolour animation.

- Embedded art per track differs from album art: key the cache by artwork URI hash when the app uses embedded per-track pictures, by albumId otherwise. Pick one rule and apply it consistently in ThemeViewModel and the Coil keyer.

- Process death and cold start: restore the last seed from DataStore (store a single Int) so the first frame is already themed; update when the player reconnects.

- Android 12+ wallpaper dynamic colour: the user-visible setting offers three modes: "Album art" (default), "System wallpaper colours" (dynamicDarkColorScheme / dynamicLightColorScheme), "Static app theme".

- High-contrast / accessibility: when the system requests high contrast text, increase the tone gap in tone() by 0.1.

- Battery and heat: colour extraction runs once per distinct album, off the main thread, on a 128 px bitmap; cost is a few milliseconds.

**T-G  Tests** **and acceptance criteria**

- Unit: schemeFromSeed() for 20 seeds (including pure red, yellow, blue, white, black, mid-grey) in light and dark; assert contrast of every on-colour pair >= 4.5:1.

- Unit: extractSeed() returns the fallback for a fully grey bitmap and a saturated seed for a coloured one.

- UI test: change track in a fake PlayerController, assert the seed flow emits and the theme state changes within 1 second.

- Screenshot tests (Paparazzi or Roborazzi) for the Now Playing screen with a red, green and blue cover.

- Manual: skip 10 tracks quickly; no flicker, no jank, no memory growth (check with Android Studio Profiler).

- Acceptance: every screen of the app uses colours derived from the current cover within 600 ms of a track change; text contrast never drops below 4.5:1; the setting can switch to system or static theme; fallback theme appears when art is missing.

**T-H  Atomic** **commit roadmap for theming**

- feat(theme): add ArtworkLoader returning a 128px bitmap with Coil caching

- feat(theme): extract seed colour with Palette and saturation filter

- feat(theme): build tonal ColorScheme from seed with contrast safety net

- feat(theme): add ThemeViewModel, seed cache and animated MusicTheme

- feat(ui): apply theme to Now Playing, mini-player, tabs and lists

- feat(settings): add theme mode setting (album art / system / static) persisted in DataStore

- test(theme): add contrast and seed extraction tests

**Phase 4: Background Playback, Notifications & System** **MediaSession**

- **4.1 Architecture & Service Lifecycle Management:** Extend MediaSessionService to construct a dedicated background service execution scope. Configure bound and started service behaviors to remain active during active playback while gracefully shutting down when the queue empties or the user dismisses the player from the recent apps matrix.

- **4.2** **MediaSession** **Callback Delegation & Command Interception:** Instantiate MediaSession.Callback routines to handle incoming actions from hardware buttons, Bluetooth headsets, smartwatches, and Android Auto. Intercept custom playback operations, validate caller credentials, and delegate control commands to the underlying ExoPlayer engine.

- **4.3 System Media Notification Provider:** Integrate Media3 default MediaNotification.Provider to bind real-time metadata, high-resolution artwork Bitmaps, dynamic seek bars, and transport controls directly to system notification slots across lock screen and shade controls.

- **4.4 Android Auto & Wear OS External System Connectivity:** Expose standard MediaLibraryService navigation trees and browse channels to auto-generate structured library hierarchies for vehicle dashboards and wearable remote accessories.

**Phase 4 – Technical Deep Dive**

**Goal / story:** music keeps playing with the app closed, the user controls it from the notification, lock screen, Bluetooth headset, car and watch, and the app behaves correctly when the system, the user or another app interferes. Phase 2 already created the service and session; Phase 4 makes the lifecycle, notification and external control production-grade.

**Version note:** Media3 session APIs evolve between releases (custom layout and media button preferences were reworked in recent versions). The structure below is stable; check each class and method name against the Media3 version in the catalog (1.11.1 at the time of writing) when implementing, and keep all such calls in the playback package.

**P4-A  Service** **lifecycle rules**

- **MediaSessionService** **manages the foreground state for you.** When the player starts playing and a controller is connected, Media3 posts the media notification and calls startForeground(); when playback stops it demotes the service to background and lets the notification be dismissed. Do not call startForeground() yourself.

- **Started vs bound:** the service is both. Controllers bind to it; Media3 additionally starts it when playback begins so it survives the UI unbinding.

- **When the app is swiped out of** **recents** (onTaskRemoved): if the player is playing, keep going (users expect music to continue); if it is paused or the queue is empty, stop the service so no empty notification remains.

- **When the queue ends:** stop playback; the notification becomes dismissible and the service stops itself after the system decides it is idle. Optionally call stopSelf() on STATE_ENDED when repeat is Off.

- **On** **destroy:** release the session and player exactly once and null the references (see the skeleton). Leaking the player keeps audio focus and a wake lock.

- **Foreground service rules by Android version:** Android 14 (API 34) requires a foregroundServiceType of mediaPlayback and the FOREGROUND_SERVICE_MEDIA_PLAYBACK permission (both already in Section 1.6). Android 12+ forbids starting a foreground service from the background in most cases; starting playback from a user tap in the app or from a media-button event on the session is allowed.

` override fun  ``onTaskRemoved``(``rootIntent``: Intent?) {` `  ``val``  player =  ``session``?.player` `  if (player == null |``| !``player``.playWhenReady``  ||  ``player.mediaItemCount``  == 0) { ` `    ``stopSelf``(``)                       // nothing audible: remove notification and service` `  }` `  // else: keep playing; the user can stop from the notification` `  ``super.onTaskRemoved``(``rootIntent``)` `}`

- Media3 also offers pauseAllPlayersAndStopSelf() on MediaSessionService for the "stop everything" case (for example a "stop after this song" or a sleep timer).

- If the system refuses to start the foreground service (restricted background launch), recent Media3 versions report it through a MediaSessionService.Listener callback for foreground-service-start-not-allowed; register one that logs and shows a non-intrusive prompt next time the app opens.

- Battery optimisation (Doze, OEM task killers): a foreground media service is exempt from Doze while playing. Some OEM skins still kill apps; add a Settings help link that explains how to exclude the app, but never request REQUEST_IGNORE_BATTERY_OPTIMIZATIONS (Play policy).

**P4-B  Notification** **permission flow (Android 13+)**

- POST_NOTIFICATIONS is a runtime permission on API 33+. Request it the first time the user starts playback (not at app launch), using the same rationale pattern as P1-A.2, with a short explanation: "Needed to show playback controls".

- If denied, playback still works. Android still shows media controls in the lock screen and quick settings player on recent versions because they come from the MediaSession, but the notification-drawer entry may be hidden. Never block playback on this permission.

- Provide a Settings row "Notifications" that deep-links to the app notification settings (Settings.ACTION_APP_NOTIFICATION_SETTINGS) when permission was permanently denied.

**P4-C**  **MediaSession.Callback: connection and command handling**

` class  ``PlaybackSessionCallback``  @Inject constructor(...) :  ``MediaSession.Callback``  { `  `   override fun  ``onConnect`` (session:  ``MediaSession`` , controller:  ``MediaSession.ControllerInfo`` ):  ``MediaSession.ConnectionResult``  { ` `    ``val``  own =  ``controller.packageName``  ==  ``session.context.packageName` `     return if (own ||  ``controller.isTrusted``) {` `      // trusted = our app, system UI, Bluetooth, Assistant (holds MEDIA_CONTENT_CONTROL or is the system)` `      MediaSession.ConnectionResult.AcceptedResultBuilder(session)` `        .``setAvailableSessionCommands``(` `          MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()` `            .add(``CustomCommands.TOGGLE_FAVORITE``)          // app-defined, see below` `            .build())` `        .build()` `    } else {` `      // Untrusted third-party controller: allow read-only access, no playback control` `      ``MediaSession.ConnectionResult.reject``()              // or accept with a reduced player command set` `    }` `  }`  `   override fun  ``onCustomCommand``(` `     session:  ``MediaSession`` , controller:  ``MediaSession.ControllerInfo``,` `    ``customCommand`` :  ``SessionCommand`` ,  ``args``: Bundle` `   ):  ``ListenableFuture``<``SessionResult``> = when (``customCommand.customAction``) {` `    ``CustomCommands.ACTION_TOGGLE_FAVORITE``  ->  ``scope.future``  { ` `      favorites.toggle(session.player.currentMediaItem?.mediaId?.toLongOrNull())` `      ``SessionResult``(``SessionResult.RESULT_SUCCESS``)` `    }` `    else -> Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))   // never ignore silently` `  }` `}`

- **Caller validation:** the service is exported, so any app can try to connect. ControllerInfo gives the package name and whether it is trusted. Reject or restrict unknown callers (Section 0.13). Do not hard-code package-name allow-lists as the only protection; package names can be spoofed in some setups, whereas isTrusted is evaluated by the framework.

- **Commands the player cannot perform** are hidden automatically: the notification shows next/previous only if the player reports COMMAND_SEEK_TO_NEXT / PREVIOUS as available, which depends on queue position and repeat mode.

- **Custom commands** (favourite heart, shuffle toggle, sleep timer) are SessionCommand objects with a string action. Expose them as buttons in the notification and on Android Auto through CommandButton entries (API for attaching them is version-specific; keep it in one method, setCustomActions()).

- **Media buttons** from headsets (single click = play/pause, double = next, triple = previous, long press may open the assistant) are translated to Player commands by the session automatically. Override onMediaButtonEvent only to change that mapping.

- **Playback resumption:** implement onPlaybackResumption so that pressing play on a Bluetooth device or the notification after the service was killed restores the last queue. It returns the saved queue and position from DataStore (format defined in Phase 5.3) without auto-playing before the user acts.

` override fun  ``onPlaybackResumption``(` `  ``mediaSession`` :  ``MediaSession`` , controller:  ``MediaSession.ControllerInfo` ` ):  ``ListenableFuture``<``MediaSession.MediaItemsWithStartPosition`` > =  ``scope.future``  { ` `  ``val``  saved =  ``playbackStore.read``(``) ?`` : throw  ``UnsupportedOperationException``(``"nothing to resume")` `  ``MediaSession.MediaItemsWithStartPosition``(``saved.tracks.map``   `` {  ``it``.``toMediaItem``() }`` ,  ``saved.index`` ,  ``saved.positionMs``)` `}`

**P4-D  Notification** **provider and artwork**

` // in  ``PlaybackService.onCreate``(), before building the session` `setMediaNotificationProvider``(` `  ``DefaultMediaNotificationProvider.Builder``(this)` `  ``  .``setChannelId``(NOTIFICATION_CHANNEL_PLAYBACK)` `  ``  .``setChannelName``(``R.string``.notification_channel_playback``)` `  ``  .``setNotificationId``(NOTIFICATION_ID_PLAYBACK)` `  ``  .build``()` `  ``  .apply``   `` {  ``setSmallIcon``(``R.drawable.ic``_stat_music``) }``        // monochrome, transparent,  ``24dp` `)`

- **Channel:** create one low-importance channel (IMPORTANCE_LOW) so playback is silent and does not pop up. The default provider creates it from the id and name above.

- **Small icon:** must be a white-on-transparent vector (ic_stat_music); a coloured icon renders as a grey square.

- **Content:** the system builds the notification from the session: title, artist and artwork from MediaMetadata, transport buttons from the available player commands, and a seek bar from the playback position on Android 13+. You do not draw any custom layout; media-style notifications must not use custom RemoteViews on modern Android.

- **Tap action:** setSessionActivity(pendingIntent) on the session opens MainActivity to the Now Playing screen. Use PendingIntent.FLAG_IMMUTABLE.

- **Artwork source:** the notification and lock screen artwork come from a BitmapLoader. The default loader may not read your album-art URIs reliably. Provide your own that reuses ArtworkLoader (P1-D.5) so the same fallback chain and cache apply.

- **Colours:** Android 12+ derives the notification colours from the artwork by itself; do not set colours manually (see T-E in the theming section).

` class  ``AppBitmapLoader`` (private  ``val``  loader:  ``ArtworkLoader`` , private  ``val``  scope:  ``CoroutineScope`` ) :  ``BitmapLoader``  { ` `   override fun  ``supportsMimeType``(``mimeType`` : String) =  ``mimeType.startsWith``("image/")` `   override fun  ``decodeBitmap`` (data:  ``ByteArray`` ):  ``ListenableFuture``<Bitmap> =` `    ``scope.future``  {  ``BitmapFactory.decodeByteArray`` (data, 0,  ``data.size``) }` `   override fun  ``loadBitmap``(``uri`` : Uri):  ``ListenableFuture``<Bitmap> =` `    ``scope.future``  {  ``loader.load``(``uri.toAlbumArt``(), 512) ?: error("no artwork") }   // failure => system default icon` `}` ` // session =  ``MediaSession.Builder``(this, player).``setBitmapLoader``(``AppBitmapLoader``(...)).build()`

- A failed future is acceptable: the notification then shows without artwork. Never block or throw on the main thread.

- Artwork is limited to about 512 px to stay under the notification binder size limit; larger bitmaps can cause TransactionTooLargeException.

**P4-E  Lock** **screen, Bluetooth and system integration**

- Lock screen and quick-settings media controls come from the MediaSession automatically; verify title, artist, artwork, position and the available buttons on at least one Pixel (stock Android) and one Samsung or Xiaomi device because OEMs render them differently.

- Bluetooth AVRCP metadata (car stereos, headsets) uses the same MediaMetadata. Titles longer than about 40 characters are truncated by many car units; this is not an app bug.

- Set the session extras or metadata duration so the system seek bar appears: MediaMetadata.durationMs must be set (done in the mapper) and the player must expose COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM.

- Android 13+ Output switcher and Android 14+ media controls use the same session; no extra code is required.

- Voice commands ("Hey Google, play ...") need onSetMediaItems/onAddMediaItems to resolve requestMetadata.searchQuery. Support at least a plain text search against Room (title, artist, album) in onAddMediaItems; return the first 50 matches.

**P4-F  Android** **Auto and Wear OS**

Android Auto browses and plays through a MediaLibraryService, which extends MediaSessionService. Migrate the service class to MediaLibraryService in this phase (the Phase 2 code carries over: the player and session are the same; the session becomes a MediaLibrarySession).

`<!-- AndroidManifest.xml -->` ` <service  ``android:name``=".``playback.PlaybackService`` "  ``android:exported``="true"` `  ``android:foregroundServiceType``="``mediaPlayback``">` `  <intent-filter>` `     <action  ``android:name``="androidx.media3.session.MediaLibraryService"/>` `     <action  ``android:name``="``android.media.browse.MediaBrowserService``"/>` `  </intent-filter>` `</service>` ` <meta-data  ``android:name``="``com.google.android.gms.car.application``"` `           ``android:resource``="@xml/``automotive_app_desc``"/>`  `<!-- res/xml/automotive_app_desc.xml -->` `<``automotiveApp``><uses name="media"/></``automotiveApp``>`

` class  ``LibraryCallback``(...) :``   ``MediaLibraryService.MediaLibrarySession.Callback``  { ` `   override fun  ``onGetLibraryRoot``(`` session: MediaLibrarySession, browser:  ``ControllerInfo`` , params:  ``LibraryParams``?) =` `    ``Futures.immediateFuture``(``LibraryResult.ofItem``(folder(ROOT_ID, "Music"), params))`  `   override fun  ``onGetChildren`` (session: MediaLibrarySession, browser:  ``ControllerInfo``,` `      ``parentId`` : String, page: Int,  ``pageSize`` : Int, params:  ``LibraryParams`` ?):  ``ListenableFuture``<``LibraryResult``<``ImmutableList``<``MediaItem``>>> =` `    ``scope.future``  { ` `      ``val``  items = when ( ``parentId``) {` `         ROOT_ID ->  ``listOf``(folder(ID_RECENT, "Recently added"), folder(ID_ALBUMS, "Albums"),` `                          folder(ID_ARTISTS, "Artists"), folder(ID_PLAYLISTS, "Playlists"), folder(ID_SONGS, "Songs"))` `         ID_ALBUMS ->  ``library.albums`` (page,  ``pageSize`` ).map {  ``it.toBrowsableItem``() }` `         ID_SONGS ->  ``library.tracks`` (page,  ``pageSize`` ).map {  ``it.toMediaItem``() }` `         else ->  ``childrenOf``(``parentId`` , page,  ``pageSize``)` `      }` `      ``LibraryResult.ofItemList``(``ImmutableList.copyOf``(items), params)` `    }` `}`  ` fun folder(id: String, title: String) =  ``MediaItem.Builder``().``setMediaId``(id)` `  .``setMediaMetadata``(``MediaMetadata.Builder``().``setTitle``(title)` `    .setIsBrowsable(true).setIsPlayable(false).setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).build()).build()`

- **Tree design:** root with at most 4 to 5 top-level folders (Android Auto limits and recommends shallow trees): Recently added, Albums, Artists, Playlists, Songs. Browsable items have isBrowsable = true and isPlayable = false; tracks are the opposite. Use media type constants (MEDIA_TYPE_FOLDER_ALBUMS, MEDIA_TYPE_ALBUM, MEDIA_TYPE_MUSIC) so the car UI can pick suitable layouts.

- **Paging:** onGetChildren receives page and pageSize; always honour them and return at most pageSize items. Large lists are cut by the car UI anyway.

- **Everything must be fast and offline:** read from Room only, never from MediaStore, never block longer than a few hundred milliseconds.

- **Driver distraction rules:** no custom screens, no video, no text entry; search is voice only through onSearch / onAddMediaItems.

- **Testing:** use the Android Auto Desktop Head Unit (DHU) from the SDK Manager and run the app in developer mode; also test with the Media Controller Test app. A real car is only needed at the end.

- **Wear OS:** media notifications from the phone are mirrored to a paired watch automatically and its media controls drive the same session. A standalone watch app is out of scope for this project; do not promise it.

**P4-G  Edge** **cases**

- User dismisses the notification while paused: the service stops; resuming from the app restarts it through the controller connection.

- The app is force-stopped from system settings: playback stops and nothing restarts it; this is expected.

- Two apps play at once: audio focus (P2-B) decides; our player pauses on permanent focus loss.

- Rapid connect/disconnect of Bluetooth: debounce UI reactions; the session handles the player state.

- Notification permission revoked while playing: the service continues; the notification may disappear on API 33+; no crash.

- Low memory: the system may kill the service; Phase 5.3 resumption restores the queue on the next play press.

- Device language change: channel name is a string resource; the system updates it on next channel creation, so keep the channel id stable.

- Sleep timer (optional but common): implement as a coroutine in the service that calls pauseAllPlayersAndStopSelf() when it expires and respects the current track end if the user chose "after this track".

**P4-H  Test** **plan**

- **Instrumented:** start the service with a MediaController from a test, play, send the app to the background, assert the service is still foreground (dumpsys or ActivityManager running services), then pause and swipe the task away and assert the service stops.

- **Callback unit tests:** onConnect with a trusted and an untrusted fake ControllerInfo; onCustomCommand with an unknown action returns ERROR_NOT_SUPPORTED; onAddMediaItems drops unknown ids.

- **Library tree tests:** onGetChildren for each parent id returns only browsable folders at the root, correct page sizes, and playable leaf items with metadata.

- **Manual device matrix:** Pixel (Android 14 or 15), Samsung (One UI), Xiaomi (MIUI/HyperOS) for lock screen and notification rendering; one Bluetooth headset (play/pause, next, previous); one car or DHU session; one smartwatch if available.

- **Permission matrix:** POST_NOTIFICATIONS granted, denied and revoked while playing.

**P4-I  Atomic** **commit roadmap for Phase 4**

- feat(playback): handle onTaskRemoved, queue end and service shutdown rules

- feat(permission): request POST_NOTIFICATIONS on first playback with rationale and settings link

- feat(playback): validate controllers in onConnect and add custom favourite command

- feat(playback): implement onPlaybackResumption using saved queue

- feat(notification): configure media notification provider, channel, icon and session activity

- feat(notification): add app BitmapLoader reusing the artwork pipeline

- feat(auto): migrate to MediaLibraryService with browse tree, paging and search

- test(playback): add service lifecycle, callback and library tree tests

- docs: add device test matrix results to the repository wiki

**P4-J  Acceptance** **criteria**

- Music keeps playing after the app is swiped away and the screen is locked; the notification shows correct title, artist, artwork and working play/pause/next/previous and seek bar.

- When paused and swiped away, the service and notification disappear within a few seconds.

- Headset buttons, Bluetooth car controls and the lock screen all control the same playback.

- An untrusted app cannot control playback; unknown custom commands return a defined error.

- Pressing play on a Bluetooth device after the app was killed restores the last queue and position.

- The app browses and plays correctly in the Android Auto DHU, with paging and voice search for title or artist.

- No crash with notification permission denied, and on API 26, 33 and 34 or higher.

**Phase 5: Playlists,** **Favorites, Shuffle & Queue Logic**

- **5.1 Relational Database Playlist Schema & DAO Layer:** Construct Room DB entities for PlaylistEntity (storing playlist ID, title, creation timestamp, and artwork metadata) alongside a PlaylistTrackCrossRef junction table (handling many-to-many relationships with track ordering indices). Expose reactive Kotlin Flow queries in DAOs for instantaneous UI updates when tracks are added, reordered, or removed. Provide optimized favoriting mechanics backed by indexed Room queries synced directly to Compose heart toggle states.

- **5.2 Shuffle Engine & Dynamic Queue State Machine:** Implement a non-repeating Fisher-Yates dynamic shuffle algorithm that maintains full historical integrity for backward navigation while enabling seamless queue re-shuffling. Build a robust queue manager state machine around Media3 MediaItem queue extensions, supporting real-time Operations (e.g., "Play Next", "Add to End of Queue", and drag-and-drop index swapping). Handle repeat modes (Repeat All, Repeat One, Off) deterministically across explicit user actions and automatic track transitions.

- **5.3 State Resumption Engine via Jetpack** **DataStore:** Persist active playback metadata state including current track ID, exact position offset in milliseconds, active queue track ordering, repeat mode, and shuffle status using Jetpack Proto DataStore. On application launch or service re-initialization, asynchronously restore the full queue snapshot into Media3 ExoPlayer without auto-triggering playback, providing a smooth continuous user experience across device reboots and process cold starts.

**Phase 6: Equalizer Integration & Audio Effects**

- **6.1** **AudioSessionId** **Mapping & DSP Engine Setup:** Retrieve the active ExoPlayer AudioSessionId via playback state listeners and bind it to native Android DSP processing nodes, including android.media.audiofx.Equalizer, BassBoost, and Virtualizer. Handle audio session lifecycle events gracefully to ensure effects re-attach seamlessly during output device switches (e.g., Bluetooth, wired headsets, internal speakers) or player resets.

- **6.2 Multi-Band Interactive Equalizer UI & Real-Time Gain Controls:** Build a dynamic 5-band or 10-band interactive Compose interface with gain sliders mapped to target center frequencies (e.g., 60 Hz, 230 Hz, 910 Hz, 3.6 kHz, 14 kHz). Range-check decibel levels against the engine's minimum and maximum band levels (in millibels) to prevent clipping and audio distortion.

- **6.3 Audio Effect Processing Pipeline (Bass Boost,** **Virtualizer** **& Loudness Enhancer):** Implement auxiliary audio processing controls for low-frequency amplification (Bass Boost strength: 0–1000 millibels), spatial 3D audio simulation (Virtualizer strength: 0–1000 millibels), and gain equalization via LoudnessEnhancer. Provide dynamic bypass switches to instantly toggle DSP effect chains on or off.

- **6.4 Preset Management, Persistence & System Equalizer Delegation:** Read system-provided EQ presets (e.g., Flat, Rock, Pop, Classical, Jazz, Heavy Metal) and support user-defined custom presets saved directly to Jetpack DataStore. Optionally expose intent triggers (AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL) to allow delegating audio adjustments to third-party system equalizers like Wavelet or device-native audio panels.

**Phase 7: Synchronized Lyrics & Ecosystem Features**

- **7.1 Multi-Format LRC Lyric Parser Engine & Embedded Tag Extractor:** Construct a high-performance parser for both synchronized .lrc external files and embedded ID3/FLAC metadata tags (SYLT and USLT frames). Parse timestamp specifiers (e.g., [mm:ss.xx] and word-level enhanced LRC tags) into an immutable, binary-searchable time-indexed datastructure. Gracefully fall back to unsynchronized text views or remote API fetching (e.g., LRCLIB / Musixmatch) when local timed lyrics are unavailable.

- **7.2 Interactive Karaoke-Style Auto-Scroll Lyric UI:** Build a fluid Jetpack Compose lyric view using LazyColumn synchronized directly with ExoPlayer current playback position state. Highlight active lines with dynamic typography scaling, glowing opacity effects, and word-by-word karaoke progress sweeps. Support user gesture overrides with smooth auto-scroll pausing and quick seek-to-timestamp taps.

- **7.3 Chromecast & Remote Media Receiver Integration:** Integrate the Media3 Cast Extension (CastPlayer) to seamlessly route playback streams to Google Cast targets (Chromecast and Cast-enabled speakers/TVs; Media3 Cast does not support AirPlay). Implement dynamic player swapping between local ExoPlayer engine and remote MediaSession controllers while preserving queue state, active position offsets, and volume controls.

- **7.4 Home Screen Widgets & Live Lock-Screen Cards:** Develop responsive home screen widgets using Jetpack Glance with real-time RemoteViews updates for playback state, track metadata, and album artwork. Leverage Android 16 system Glance components and MediaSession live notification controls for enhanced platform ecosystem connectivity.

**Phase 8: Performance Optimization, Edge Cases & Testing**

- **8.1 Memory & Image Cache Tuning:** Optimize memory consumption for artwork rendering via Coil disk and memory caching, preventing GC lag during fast list scrolling.

- **8.2 Edge Cases & Comprehensive Testing:** Write unit tests for Room DAOs, state machines, and LRC parsers. Handle edge cases like corrupted audio files, headset disconnects, missing metadata, and storage permission revocations.

**4. Architectural Scope & Target Decision**

Before proceeding into Phase 1 code, select the target application scope:

 

- **Scope Choice A: Local Music Player** *(Recommended)* *Plays downloaded audio files stored on the device (e.g.,* *Poweramp,* *Musicolet).* *Focuses on high-performance local scanning, library organization, and fluid playback.*

- **Scope Choice B: Cloud Streaming Player** *Streams tracks from remote APIs/servers (e.g., Spotify, YouTube Music).* *Requires token auth, audio streaming networks, remote caching, and dynamic content APIs.*

**5. Reference Documentation**

- **Android Media3** **ExoPlayer** **Guide:** [https://developer.android.com/media/media3/exoplayer](https://developer.android.com/media/media3/exoplayer)

- **Background Playback &** **MediaSessionService** **Guide:** [https://developer.android.com/media/media3/session/background-playback](https://developer.android.com/media/media3/session/background-playback)


