# Mutadio — Android Implementation Handoff Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Status:** design approved in session on 2026-11-25. No code exists yet. This document is the handoff.

**Goal:** An ad-free, account-free Android internet-radio player with a dot-matrix world explorer, a real spectrum-driven ASCII visualizer, and reliable screen-off playback.

**Architecture:** Single-module Kotlin/Compose app (`:app`). A Media3 `MediaSessionService` owns playback, stream fallback, sleep timer and the notification. A custom `AudioSink` wrapper taps decoded PCM into an FFT; a Compose glyph-grid renderer draws five generative "receivers" driven by that spectrum. A caching radio-browser.info client with mirror failover feeds Explore, search and the map. All state is local JSON; no backend.

**Tech stack:** Kotlin 2.0.21, Jetpack Compose (BOM 2024.12.01), Material 3, Media3 1.5.1, OkHttp 4.12.0, kotlinx.serialization 1.7.3, Coil 2.7.0, Navigation Compose. AGP 8.7.3, Gradle 8.9, JDK 17, compileSdk/targetSdk 35, minSdk 26.

**Spec:** this document, §1. There is no separate spec file; the design below is the agreed one. Task 1 copies the design into the repo as `docs/superpowers/specs/2026-11-25-mutadio-design.md`.

---

## 1. Design

### Intent

Mutadio exists because radio apps are noisy: banners, accounts, recommendation feeds that are really ads, and playback that dies when the screen locks. Mutadio is a pocket radio for exploring the world's stations with a calm, terminal-inspired interface. Success means: it plays for hours with the screen off, a dead station never looks like a frozen app, and curiosity is rewarded — tap a country on the map, spin the dial, find a station you would never have searched for.

### Who and why

One user: the person who asked for it. They listen on an Android phone in a pocket, screen off. They like RadioCLI's monochrome terminal style and animated ASCII receivers, and they want rich exploration of new international stations plus a visualizer that reacts to the music.

### Product principles

1. **Playback is sacred.** Screen off, app swiped away, headphones unplugged, network flapping — never crash, never hang, never silently die.
2. **Quiet surface.** No ads, no accounts, no analytics, no push, no onboarding carousel. Network only for the directory, the stream and its favicon.
3. **One screen deep.** Every station is reachable in two taps: Explore → station, or Library → station.
4. **Show the world, not an algorithm.** Exploration is geographic and human: countries, languages, genres, distance. Discovery rails are transparent (trending, loved, best quality, recently verified).
5. **The visualizer is honest.** It reacts to the actual decoded audio, and when it cannot, it says so visually by falling back to clock-driven motion rather than pretending.

### Experience

Three tabs plus a full-screen map:

- **EXPLORE** — wordmark, search field, a compact dot-matrix world preview, country/language/genre pickers, four discovery rails, and a **SPIN THE DIAL** action. Results are rows: favicon square, station name, `COUNTRY · 128 KBPS · MP3`, favourite star.
- **NOW** — a bordered receiver panel occupying the top ~55%, station name, meta line, current track line (`▸ Artist — Title` from ICY metadata when available), transport (favourite, sleep timer, play/pause, spin), and a small state line for tuning/buffering/retrying. The visualizer style is chosen by tapping the panel's corner label.
- **LIBRARY** — favourites, recents, sleep-timer state, export.
- **MAP** — full-screen dot world, pan/zoom, station clusters; tapping a cluster opens a distance-sorted station sheet.
- **Mini player** — 56 dp row above the tab bar on Explore and Library.

Copy is terse, monospaced and upper-case for labels; station names are shown as-is (sanitised). Empty states are wry but quiet: `NO SIGNALS SAVED` / `Star a station and it lands here.`

### Look

Phosphor terminal. Tokens (exact values, Task 1):

| token | green (default) | amber | ice |
|---|---|---|---|
| background | `#0A0F0A` | `#0F0B06` | `#060D0F` |
| surface | `#0E150F` | `#171008` | `#091417` |
| line | `#1E2B21` | `#2B2114` | `#142A2F` |
| dim | `#2E5B3C` | `#5B432E` | `#2E5B66` |
| mid | `#4FAE6B` | `#AE7F4F` | `#4F9EAE` |
| accent | `#7CFC9A` | `#FFB454` | `#8CD9FF` |
| bright | `#D6FFE2` | `#FFE6C8` | `#D6F4FF` |
| warning | `#FFB454` | `#FFB454` | `#FFB454` |
| error | `#FF6B6B` | `#FF6B6B` | `#FF6B6B` |

Type: JetBrains Mono Regular/Medium/Bold bundled (OFL licence in `NOTICE-JetBrainsMono.txt`). No Material purple anywhere; dynamic colour off. Corners 0–2 dp, dividers 1 dp `line`, no elevation, no shadows, no gradients, no ripple beyond a 6% accent tint. Icons are drawn (Canvas or vector), not Material icon fonts.

### Scope — v1

Map exploration; country/language/genre browse; search with codec, minimum-bitrate, HTTPS and HLS filters; discovery rails; spin-the-dial; favourites, recents and export; background playback with lock-screen/notification/headset controls; sleep timer; five receivers with real spectrum; settings (accent, quality floor, reduced motion). Local-only data.

### Non-goals — v1

Alarms, listening stats/history graphs, playlist import, Android Auto, widgets, Chromecast, EQ, recording, in-app volume slider (hardware media keys handle volume), iOS, cloud sync, accounts, Play Store release.

### Anti-goals

Anything that makes the app feel like a brochure; a visualizer that is fake without saying so; permission prompts for things the app does not need (no location, no microphone); telemetry; infinite feeds that replace curation; dark patterns of any kind.

### Constraints

- Streams' own ads cannot be removed. Do not attempt to strip or re-encode audio. The app itself contains no ads.
- radio-browser.info is community infrastructure: identify with `User-Agent: Mutadio/0.1 (Android)`, ≤4 requests/second (default 300 ms between directory calls), cache aggressively, `hidebroken=true`.
- Some stations have no coordinates; some are broken even when marked OK; some favicons are HTTP-only. Coil must fall back to the glyph placeholder without leaving a gap.
- Cleartext HTTP is allowed at the platform level because many international streams are HTTP-only, but the app filters those out by default (`httpsOnly=true`). A user can opt in to HTTP stations in Settings; nothing secret is ever sent, streams are public. Never send credentials to a stream or favicon host.
- Phone: the machine already has JDK 17, Android SDK 35, build-tools 34/35, AVD `Medium_Phone_API_37.0` running as `emulator-5554`, and `adb`. Gradle is **not** installed; the wrapper must be bootstrapped (Task 1). Node is irrelevant.

---

## 2. Global Constraints

- Project root `/home/niklas/Mutadio`; package/namespace/applicationId `app.mutadio`; app label `Mutadio`.
- Versions are pinned in §5. Do not upgrade AGP/Kotlin/Compose beyond them without a build check; the installed SDK is 35.
- Domain, directory and visualizer logic live in **Android-free Kotlin** so JVM unit tests need no emulator. Android types stay in `ui/`, `playback/` service glue and `data/` file IO.
- Screens are stateless composables: `XxxScreen(state, actions)`; ViewModels own state. This is what makes Compose tests cheap.
- No new permissions beyond `INTERNET`, `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`. No `RECORD_AUDIO`, no location.
- No ad, analytics, crash-reporting or attribution SDK. No network calls to anything except the three radio-browser mirrors (directory), stream URLs (playback) and favicon URLs (Coil).
- Every animation stops when the window is not resumed or the screen is off. Reduced-motion yields a static receiver frame.
- Accessibility: all controls ≥48 dp, `contentDescription` on every action, `stateDescription` for play/pause, visualizer excluded from TalkBack as decorative, text respects system font scale (use `sp`).
- Commits: one per task, conventional messages (`feat:`, `test:`, `chore:`). Do not push; no remote is configured.

### Review Focus

These are the failure modes most likely to bite the user; each has a test in the owning task.

1. **Dead or silent stream looks like a frozen app.** Expectation: visibly retry, then a `SIGNAL LOST` state with a next-station action. Task 6.
2. **Playback dies when the screen locks or the app is swiped away.** Expectation: keeps playing for 30+ minutes with the notification intact. Task 11 scripted check.
3. **Visualizer freezes or blanks on streams whose PCM the tap cannot see.** Expectation: within 2 s it switches to clock-driven motion and keeps drawing. Task 8.
4. **Stations without coordinates vanish from the app.** Expectation: absent from the map dots only; present and playable in search, country, genre and rails. Tasks 3 and 10.
5. **Directory outage gives a blank screen.** Expectation: stale cached results plus an explicit `DIRECTORY UNREACHABLE · SHOWING CACHED` badge. Tasks 2 and 5.

---

## 3. File Structure

```
/home/niklas/Mutadio
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradle/libs.versions.toml
├── gradlew, gradlew.bat, gradle/wrapper/
├── local.properties                  # sdk.dir, gitignored
├── .gitignore
├── README.md
├── NOTICE-JetBrainsMono.txt
├── docs/superpowers/
│   ├── specs/2026-11-25-mutadio-design.md
│   └── plans/2026-11-25-mutadio-android.md
├── tools/
│   ├── data/ne_110m_land.geojson
│   └── bake_world_map.py
├── scripts/
│   ├── verify.sh
│   └── check_background.sh
├── dist/                             # built APKs, gitignored
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── assets/world_dots.bin
        │   ├── res/font/jetbrains_mono_{regular,medium,bold}.ttf
        │   ├── res/values/{strings,themes}.xml
        │   ├── res/values-v31/themes.xml
        │   ├── res/drawable/{ic_stat_mutadio,ic_launcher_foreground}.xml
        │   ├── res/mipmap-anydpi-v26/{ic_launcher,ic_launcher_round}.xml
        │   └── java/app/mutadio/
        │       ├── MutadioApplication.kt
        │       ├── AppGraph.kt
        │       ├── MainActivity.kt
        │       ├── core/model/{Station,StationFilters,Discovery,DirectoryOptions,Accent}.kt
        │       ├── core/net/{Directory,RadioBrowserClient,RadioBrowserDto,MirrorSelector,HttpFactory}.kt
        │       ├── core/data/{DirectoryCache,DirectoryResult,JsonStore,LibraryRepository,SettingsRepository}.kt
        │       ├── core/explore/{DiscoveryQuery,ExploreRepository,ExploreDefaults}.kt
        │       ├── core/geo/{Geo,MapModel,MapClusters}.kt
        │       ├── playback/{PlaybackService,PlaybackRepository,PlaybackQueue,StreamResolver,FallbackController,SleepTimer,TapRenderersFactory,TapAudioSink,PcmTap}.kt
        │       ├── viz/{Fft,SpectrumAnalyzer,Spectrum,SyntheticSpectrum,GlyphGrid,Receiver,Receivers,VisualizerSource}.kt
        │       └── ui/
        │           ├── theme/{Color,Type,Theme}.kt
        │           ├── shell/{MutadioApp,MutadioNav,MiniPlayer}.kt
        │           ├── common/{Stock,Favicon,SectionHeader,StationRow,OfflineBadge}.kt
        │           ├── explore/{ExploreScreen,ExploreViewModel,ExploreUiState,FilterSheet,PickerSheet}.kt
        │           ├── map/{MapScreen,MapViewModel,WorldMapCanvas,StationSheet}.kt
        │           ├── player/{NowPlayingScreen,PlayerViewModel,ReceiverPanel}.kt
        │           ├── library/{LibraryScreen,LibraryViewModel}.kt
        │           └── settings/SettingsSheet.kt
        ├── test/java/app/mutadio/…          # JVM unit tests, mirrors package tree
        │   └── resources/fixtures/…          # directory JSON, goldens
        └── androidTest/java/app/mutadio/…    # Compose + asset tests
```

Files that change together sit together: all visualizer math in `viz/`, all fallback logic in `playback/`, all directory wire concerns in `core/net/`.

---

## 4. Pinned Versions and Build

`gradle/libs.versions.toml`:

```toml
[versions]
agp = "8.7.3"
kotlin = "2.0.21"
composeBom = "2024.12.01"
media3 = "1.5.1"
okhttp = "4.12.0"
serialization = "1.7.3"
coroutines = "1.9.0"
navigation = "2.8.5"
lifecycle = "2.8.7"
activity = "1.9.3"
coreKtx = "1.15.0"
coil = "2.7.0"
junit = "4.13.2"
truth = "1.4.4"
mockwebserver = "4.12.0"
androidxTestJunit = "1.2.1"
espresso = "3.6.1"
```

Plugins: `com.android.application`, `org.jetbrains.kotlin.android`, `org.jetbrains.kotlin.plugin.compose`, `org.jetbrains.kotlin.plugin.serialization` — all at the pinned versions.

Libraries: Compose BOM + `ui`, `ui-tooling-preview`, `material3`; `activity-compose`, `navigation-compose`, `lifecycle-runtime-compose`, `lifecycle-viewmodel-compose`; `media3-exoplayer`, `media3-session`; `okhttp`; `kotlinx-serialization-json`; `coil-compose`; `core-ktx`. Debug: `ui-tooling`, `ui-test-manifest`. Test: `junit`, `truth`, `kotlinx-coroutines-test`, `mockwebserver`. AndroidTest: `androidx.test.ext:junit`, `espresso-core`, Compose `ui-test-junit4`.

`app/build.gradle.kts`: namespace `app.mutadio`, compileSdk 35, minSdk 26, targetSdk 35, Java/Kotlin 17, `buildFeatures { compose = true; buildConfig = true }`, `packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"`, release build reuses the debug signing config (personal sideload only), minify off for v1.

`AndroidManifest.xml` permissions and service:

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.WAKE_LOCK" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

<application android:name=".MutadioApplication"
    android:label="Mutadio"
    android:usesCleartextTraffic="true"
    android:enableOnBackInvokedCallback="true" …>
  <activity android:name=".MainActivity" android:exported="true">…</activity>
  <service android:name=".playback.PlaybackService"
      android:exported="true"
      android:foregroundServiceType="mediaPlayback">
    <intent-filter>
      <action android:name="androidx.media3.session.MediaSessionService" />
    </intent-filter>
  </service>
</application>
```

Bootstrap commands (no local Gradle):

```bash
cd /home/niklas/Mutadio
curl -fsSL -o /tmp/gradle-8.9-bin.zip https://services.gradle.org/distributions/gradle-8.9-bin.zip
unzip -q /tmp/gradle-8.9-bin.zip -d /tmp/gradle
/tmp/gradle/gradle-8.9/bin/gradle wrapper --gradle-version 8.9 --distribution-type bin
echo "sdk.dir=/home/niklas/Android/Sdk" > local.properties
./gradlew --version   # must report Gradle 8.9, JVM 17
```

Standard commands: `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug`, `./gradlew :app:connectedDebugAndroidTest` (emulator must be running), `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

---

## 5. Tasks

### Task 1: Project bootstrap, design system, app shell

**Files:**
- Create: build files, manifest, `MainActivity.kt`, `MutadioApplication.kt`, `AppGraph.kt`, `core/model/Accent.kt`, `ui/theme/{Color,Type,Theme}.kt`, `ui/shell/{MutadioApp,MutadioNav,MiniPlayer}.kt`, placeholder screens, fonts, icons, `README.md`, `.gitignore`, design/plan docs in `docs/superpowers/`.
- Test: `app/src/androidTest/java/app/mutadio/ui/shell/ShellNavigationTest.kt`.

**Interfaces — produces:**
```kotlin
enum class Tab { EXPLORE, NOW, LIBRARY }
@Composable fun MutadioApp()
@Composable fun MutadioTheme(accent: Accent = Accent.GREEN, content: @Composable () -> Unit)
@Serializable enum class Accent { GREEN, AMBER, ICE }
```

- [ ] Create the directory, `git init`, `.gitignore` (`*.iml`, `.gradle/`, `local.properties`, `build/`, `dist/`, `.idea/`, `*.keystore`), and a root `LICENSE` (MIT, `Copyright (c) 2026`).
- [ ] Bootstrap Gradle exactly as in §4; confirm `./gradlew --version` shows 8.9 / JVM 17.
- [ ] Write the version catalog, root and app build files, `gradle.properties` (`org.gradle.jvmargs=-Xmx3g`, `android.useAndroidX=true`, `kotlin.code.style=official`), and the manifest from §4.
- [ ] Download fonts and licence:
  ```bash
  curl -fsSL -o app/src/main/res/font/jetbrains_mono_regular.ttf https://github.com/JetBrains/JetBrainsMono/raw/master/fonts/ttf/JetBrainsMono-Regular.ttf
  curl -fsSL -o app/src/main/res/font/jetbrains_mono_medium.ttf  https://github.com/JetBrains/JetBrainsMono/raw/master/fonts/ttf/JetBrainsMono-Medium.ttf
  curl -fsSL -o app/src/main/res/font/jetbrains_mono_bold.ttf    https://github.com/JetBrains/JetBrainsMono/raw/master/fonts/ttf/JetBrainsMono-Bold.ttf
  curl -fsSL -o NOTICE-JetBrainsMono.txt https://raw.githubusercontent.com/JetBrains/JetBrainsMono/master/OFL.txt
  mkdir -p app/src/main/assets/licenses && cp NOTICE-JetBrainsMono.txt app/src/main/assets/licenses/JetBrainsMono-OFL.txt
  ```
  If GitHub is unreachable, fall back to `FontFamily.Monospace` and record the deviation in the README; do not silently ship a different look.
- [ ] Implement `Color.kt` with the nine tokens and three `AccentPalette` values from §1; `Type.kt` with the bundled family and a 6-step scale (display 28/18, title 18/16, body 14/14, meta 12/12, micro 10/10, line-height 1.35); `Theme.kt` exposing `MaterialTheme` with `colorScheme` built from tokens, `typography`, `shapes` (0–2 dp), status bar transparent, `WindowCompat` light bars off.
- [ ] Implement the shell: top wordmark row (`MUTADIO` + version micro-label + a `SET` text action), content `NavHost` (`explore`, `map`, `player`, `library`), custom 48 dp tab row with labels `EXPLORE`, `NOW`, `LIBRARY`, mini-player slot above it on Explore/Library. Placeholder screens show only their title so navigation is testable.
- [ ] Write `ShellNavigationTest` (tab nodes carry `testTag("tab-explore" | "tab-now" | "tab-library")`):
  ```kotlin
  @get:Rule val rule = createAndroidComposeRule<MainActivity>()
  @Test fun tabs_switch_destinations() {
      rule.onNodeWithTag("tab-library").performClick()
      rule.onNodeWithText("NO SIGNALS SAVED").assertIsDisplayed()
      rule.onNodeWithTag("tab-explore").performClick()
      rule.onNodeWithText("SEARCH STATIONS").assertIsDisplayed()
  }
  ```
- [ ] Run: `./gradlew :app:installDebug :app:connectedDebugAndroidTest`. Expected: BUILD SUCCESSFUL; 1 test passed. Capture `adb exec-out screencap -p > /tmp/mutadio-shell.png` and eyeball the palette.
- [ ] Commit: `feat: bootstrap Mutadio shell and terminal design system`.

### Task 2: Directory models and caching client

**Files:**
- Create: `core/model/{Station,StationFilters,Discovery}.kt`, `core/net/{Directory,RadioBrowserDto,RadioBrowserClient,MirrorSelector,HttpFactory}.kt`, `core/data/{DirectoryCache,DirectoryResult,JsonStore}.kt`.
- Test: `core/net/RadioBrowserDtoTest.kt`, `core/net/RadioBrowserClientTest.kt`, `core/data/DirectoryCacheTest.kt`; fixture `app/src/test/resources/fixtures/stations.json`.

**Interfaces — produces:**
```kotlin
@Serializable data class Station(
    val id: String, val name: String, val url: String, val resolvedUrl: String?,
    val homepage: String?, val faviconUrl: String?, val tags: List<String>,
    val country: String, val countryCode: String, val languages: List<String>,
    val votes: Int, val codec: String, val bitrateKbps: Int, val isHls: Boolean,
    val lastCheckOk: Boolean, val clickTrend: Int,
    val latitude: Double?, val longitude: Double?,
)
data class StationFilters(
    val countryCode: String? = null, val language: String? = null, val genreTag: String? = null,
    val codec: String? = null, val minBitrateKbps: Int = 0,
    val httpsOnly: Boolean = true, val includeHls: Boolean = true,
)
enum class Discovery { TRENDING, MOST_LOVED, BEST_QUALITY, RECENTLY_VERIFIED }
data class DirectoryResult<T>(val data: T, val fromCache: Boolean)
data class CountryOption(val code: String, val name: String, val stationCount: Int)
data class LanguageOption(val name: String, val iso639: String?, val stationCount: Int)
data class TagOption(val name: String, val stationCount: Int)
data class DirectoryStats(val stations: Int, val countries: Int, val languages: Int, val tags: Int)
sealed class DirectoryException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class Offline(cause: Throwable?) : DirectoryException("directory unreachable", cause)
    class Server(val code: Int) : DirectoryException("directory returned $code")
    class Parse(cause: Throwable) : DirectoryException("directory response unreadable", cause)
}
interface Directory {
    suspend fun search(query: String, filters: StationFilters, limit: Int = 60, offset: Int = 0): DirectoryResult<List<Station>>
    suspend fun discovery(kind: Discovery, filters: StationFilters, limit: Int = 24): DirectoryResult<List<Station>>
    suspend fun mapLayer(filters: StationFilters, limit: Int = 500): DirectoryResult<List<Station>>
    suspend fun random(filters: StationFilters): DirectoryResult<Station?>
    suspend fun station(id: String): DirectoryResult<Station?>
    suspend fun countries(): DirectoryResult<List<CountryOption>>
    suspend fun languages(): DirectoryResult<List<LanguageOption>>
    suspend fun genres(limit: Int = 60): DirectoryResult<List<TagOption>>
    suspend fun stats(): DirectoryResult<DirectoryStats>
}
```

- [ ] Write the failing DTO test using a fixture with three stations: normal; whitespace-only name with null favicon/coords; `hls: 1` with `url_resolved: null`. Assertions: `url_resolved` falls back to `url`; whitespace names become `Unnamed station`; tags split and trimmed; `language` split on `,`; `hls` maps to `isHls`; null coords stay null; bitrate 0 stays 0.
- [ ] Run: `./gradlew :app:testDebugUnitTest --tests '*RadioBrowserDtoTest'`. Expected: FAIL (no DTO).
- [ ] Implement `RadioBrowserDto` with `@SerialName` for the wire names (note `stationuuid`, `url_resolved`, `geo_lat`, `geo_long`, `lastcheckok`, `clicktrend`, `ssl_error`), nullable fields and safe defaults, plus `toStation()` applying the rules above.
- [ ] Implement `DirectoryCache`: JSON bodies on disk keyed by a SHA-1 of the request URL; `write(key, body)`, `read(key, ttlMs)` fresh-only, `readStale(key)`; injected `clock: () -> Long`. Write atomically (temp file + rename).
- [ ] Test cache: write, read fresh; advance 25 h, `read(ttl=24h)` is null while `readStale` returns the body; corrupt file yields null, not an exception. Run: `--tests '*DirectoryCacheTest'`.
- [ ] Implement `RadioBrowserClient` with OkHttp: mirrors `https://de1.api.radio-browser.info`, `https://nl1.api.radio-browser.info`, `https://at1.api.radio-browser.info`; `User-Agent: Mutadio/0.1 (Android)`; 8 s connect/read timeouts; `MirrorSelector` advancing on `IOException` or 5xx and remembering the working mirror; `sleeper: suspend (Long) -> Unit = { delay(it) }` with 300 ms minimum between calls; query built with `HttpUrl.Builder`.
- [ ] Client behaviour: on success write cache and return `fromCache=false`; on `IOException`/5xx/parse failure return stale cache when present (`fromCache=true`) else throw `DirectoryException`. Cache TTLs: search/discovery/map 24 h, station 24 h, countries/languages/tags 7 d, stats 1 h, random 10 min. Filter on the URL that will actually play (`resolvedUrl ?: url`): `httpsOnly` drops non-`https` URLs and `ssl_error != 0`; `includeHls=false` drops HLS; `bitrateKbps < minBitrateKbps` drops; dedupe by id. `mapLayer` always sends `has_geo_info=true`, `order=votes&reverse=true`, `hidebroken=true`, and pages with `offset` until `limit` or exhaustion.
- [ ] Test with MockWebServer: mirror A returns 503, B returns the fixture → result from B, A asked first, UA header equals `Mutadio/0.1 (Android)`; mirrors rotate once and stay; an `IOException` with a warm cache returns `fromCache=true`; `httpsOnly` drops an `http://` station; `mapLayer` sends `has_geo_info=true` and pages with `offset`. Run: `--tests '*RadioBrowserClientTest'`.
- [ ] Implement `HttpFactory` (one OkHttpClient, 5 MB cache, no interceptors that log bodies) and `JsonStore` (atomic JSON read/write used by Task 4).
- [ ] Sanitise taxonomy responses: countries need a two-letter `iso_3166_1` and count ≥ 1; languages drop names containing `#`, `+` or a leading digit (the directory contains junk such as `#japan` and `+7 languages`) and keep `iso_639` when present; tags drop blank/oversized names. Add assertions for these filters to `RadioBrowserClientTest`.
- [ ] Commit: `feat: add cached radio-browser directory client`.

### Task 3: Explore domain — queries, genres, distance, clusters

**Files:**
- Create: `core/explore/{DiscoveryQuery,ExploreDefaults,ExploreRepository}.kt`, `core/geo/{Geo,MapModel,MapClusters}.kt`.
- Test: `core/explore/DiscoveryQueryTest.kt`, `core/explore/ExploreRepositoryTest.kt`, `core/geo/GeoTest.kt`, `core/geo/MapClustersTest.kt`.

**Interfaces — consumes:** `Directory`, `Station`, `StationFilters`, `Discovery` (Task 2).
**Produces:**
```kotlin
object DiscoveryQuery { fun build(kind: Discovery, filters: StationFilters, limit: Int, offset: Int = 0): String }
object ExploreDefaults { val genres: List<String> }
class ExploreRepository(private val directory: Directory) {
    suspend fun home(filters: StationFilters): HomeFeed
    suspend fun search(query: String, filters: StationFilters, offset: Int = 0): DirectoryResult<List<Station>>
    suspend fun spin(filters: StationFilters): DirectoryResult<Station?>
    suspend fun byCountry(code: String, filters: StationFilters, limit: Int = 100): DirectoryResult<List<Station>>
    suspend fun byGenre(tag: String, filters: StationFilters, limit: Int = 100): DirectoryResult<List<Station>>
    suspend fun countries(): DirectoryResult<List<CountryOption>>
    suspend fun languages(): DirectoryResult<List<LanguageOption>>
    suspend fun genres(): List<String>
}
data class HomeFeed(val trending: List<Station>, val loved: List<Station>, val quality: List<Station>, val verified: List<Station>, val fromCache: Boolean)
data class LatLon(val lat: Double, val lon: Double)
object Geo {
    fun project(p: LatLon): Pair<Float, Float>   // x in 0..1 (lon), y in 0..1 (lat, north at 0)
    fun haversineKm(a: LatLon, b: LatLon): Double
}
data class StationCluster(val centerLat: Double, val centerLon: Double, val stations: List<Station>) { val count get() = stations.size }
object MapClusters { fun cluster(stations: List<Station>, cellDeg: Double): List<StationCluster> }
```

- [ ] Test `DiscoveryQuery` exact URLs: trending → `order=clicktrend&reverse=true`; most loved → `order=votes&reverse=true`; best quality → `order=bitrate&reverse=true&bitrateMin=max(filters.minBitrateKbps, 192)`; recently verified → `order=lastchecktime&reverse=true`. Assert the exact built query including `hidebroken=true`, `limit`, `offset`, `codec`, `countrycode`, `language`, `tag`, and `is_https=true` only while `httpsOnly` is on. (`bitrateMin` and `is_https` were verified against the live API on 2026-11-25; `hidebroken=true` is mandatory in every query.)
- [ ] Implement `DiscoveryQuery` and `ExploreDefaults.genres` (28 entries, in this order): `jazz, classical, electronic, rock, pop, hip hop, soul, funk, blues, folk, country, metal, punk, indie, ambient, chillout, lounge, house, techno, trance, drum and bass, reggae, salsa, latin, bollywood, k-pop, j-pop, oldies`.
- [ ] Test `ExploreRepository` with a fake `Directory`: `home()` returns four rails and propagates `fromCache=true` if any rail came from cache; `byGenre` passes the tag filter; `genres()` keeps curated order and omits directory tags not in the curated list; `spin()` returns null on empty.
- [ ] Implement `ExploreRepository`. `home()` fetches rails sequentially (the client's rate limit is global) and tolerates a single failed rail by leaving it empty rather than failing the screen.
- [ ] Test `Geo`: `project(LatLon(0,0)) == (0.5f, 0.5f)`; poles and antimeridian map to 0/1; Berlin–Paris distance is 878 ± 5 km; projection is monotonic north→0.
- [ ] Implement `Geo`. Projection: `x=(lon+180)/360`, `y=(90-lat)/180`, clamped.
- [ ] Test `MapClusters`: stations at 0.1/0.2 lat with `cellDeg=0.5` share a cell; 0.1/1.2 do not; null-coordinate stations are excluded; cluster centroid is the mean of member coordinates; result is stable-sorted by cell.
- [ ] Implement `MapClusters` with `floor((lat+90)/cellDeg)` cells, excluding nulls and out-of-range coordinates.
- [ ] Commit: `feat: add explore queries, distance sorting and map clustering`.

### Task 4: Local library and settings persistence

**Files:**
- Create: `core/data/{LibraryRepository,SettingsRepository}.kt`.
- Modify: `core/model/Accent.kt` if Task 1 put `Accent` elsewhere (it must be a single Android-free definition under `core/model/`, used by both theme and settings).
- Test: `core/data/LibraryRepositoryTest.kt`, `core/data/SettingsRepositoryTest.kt`.

**Interfaces — produces:**
```kotlin
@Serializable data class SavedStation(val station: Station, val savedAtMs: Long)
@Serializable data class LibrarySnapshot(val favourites: List<SavedStation> = emptyList(), val recents: List<SavedStation> = emptyList())
class LibraryRepository(file: File, clock: () -> Long = System::currentTimeMillis) {
    val library: StateFlow<LibrarySnapshot>
    fun isFavourite(id: String): Boolean
    fun toggleFavourite(station: Station)
    fun recordPlayed(station: Station)
    fun exportJson(): String
    fun importJson(json: String): Result<Unit>
}
// enum class Accent { GREEN, AMBER, ICE } is defined once in core/model/Accent.kt (Task 1).
@Serializable data class Settings(
    val accent: Accent = Accent.GREEN, val minBitrateKbps: Int = 0,
    val httpsOnly: Boolean = true, val reduceMotion: Boolean = false,
    val receiverId: String = "matrix", val lastStationId: String? = null,
    val sleepDurationMinutes: Int = 30,
)
class SettingsRepository(file: File) {
    val settings: StateFlow<Settings>
    fun update(transform: (Settings) -> Settings)
}
```

Task 1 must therefore create `core/model/Accent.kt` (Android-free) rather than declaring the enum inside `ui/theme/Color.kt`; the theme maps the enum to its palette.

- [ ] Test library: toggle adds then removes; favourites newest-first; `recordPlayed` moves an existing station to the front, trims recents to 30, and never duplicates; a second repository instance on the same file sees the state; a corrupt file starts empty; a failed import leaves the previous library intact.
- [ ] Implement `LibraryRepository` with a `Mutex`, an in-memory `MutableStateFlow`, and atomic whole-file JSON writes. Run tests until green.
- [ ] Test settings: defaults; update persists across instances; unknown enum value or corrupt file falls back to defaults (do not crash).
- [ ] Implement `SettingsRepository` the same way. Do not add DataStore: JSON files keep these tests pure-JVM.
- [ ] Commit: `feat: persist favourites, recents and settings as local JSON`.

### Task 5: Explore UI, station rows, library screen

**Files:**
- Create: `ui/common/{Stock,Favicon,SectionHeader,StationRow,OfflineBadge}.kt`, `ui/explore/{ExploreUiState,ExploreViewModel,ExploreScreen,FilterSheet,PickerSheet}.kt`, `ui/library/{LibraryViewModel,LibraryScreen}.kt`.
- Test: `ui/explore/ExploreViewModelTest.kt`, `ui/library/LibraryViewModelTest.kt`, `app/src/androidTest/java/app/mutadio/ui/explore/ExploreScreenTest.kt`.

**Interfaces — consumes:** everything from Tasks 2–4. **Produces:**
```kotlin
data class ExploreUiState(
    val query: String = "", val filters: StationFilters = StationFilters(),
    val home: HomeFeed? = null, val results: List<Station> = emptyList(),
    val countries: List<CountryOption> = emptyList(), val languages: List<LanguageOption> = emptyList(),
    val genres: List<String> = emptyList(),
    val isLoading: Boolean = false, val fromCache: Boolean = false,
    val error: String? = null, val showFilters: Boolean = false,
)
class ExploreViewModel(private val repo: ExploreRepository, private val settings: SettingsRepository) : ViewModel() {
    val state: StateFlow<ExploreUiState>
    fun setQuery(q: String); fun applyFilters(f: StationFilters); fun openFilters(); fun closeFilters(); fun spin(); fun refresh()
}
@Composable fun ExploreScreen(
    state: ExploreUiState, onQueryChange: (String) -> Unit, onOpenStation: (Station) -> Unit,
    onToggleFavourite: (Station) -> Unit, onOpenMap: () -> Unit,
    onOpenFilters: () -> Unit, onCloseFilters: () -> Unit, onApplyFilters: (StationFilters) -> Unit,
    onSpin: () -> Unit,
)
@Composable fun LibraryScreen(favourites: List<SavedStation>, recents: List<SavedStation>, onOpenStation: (Station) -> Unit,
    onToggleFavourite: (Station) -> Unit, onExport: () -> Unit)
```

- [ ] Test ViewModel debounce and staleness: setQuery("ja"), setQuery("jazz") within 350 ms → exactly one `search("jazz")`; a slow response for "ja" arriving after "jazz" is ignored (fake repo with controllable delays); filters trigger a new search; `fromCache=true` surfaces `DIRECTORY UNREACHABLE · SHOWING CACHED`; a thrown error with cached data still renders results; empty query returns to rails.
- [ ] Implement `ExploreViewModel` with `MutableStateFlow`, `debounce(350).distinctUntilChanged().flatMapLatest`, `viewModelScope`, and settings-driven default filters (min bitrate, HTTPS). Load countries/languages/genres once on init; a taxonomy failure leaves the pickers empty but must not break the screen.
- [ ] Test taxonomy loading: a successful load populates the pickers; a failing load leaves them empty and keeps stations visible.
- [ ] Test `LibraryViewModel` sorting and remove behaviour; no network access.
- [ ] Implement stateless rows/sections: `StationRow` (48 dp min height, favicon 32 dp with glyph placeholder `◍`, name ellipsised 1 line, meta line `COUNTRY · 128 KBPS · MP3`, star button with `contentDescription = "Favourite <name>"`, semantics merge). `OfflineBadge` is a 1 dp-border chip in `warning`. `Stock` shows 3 skeleton rows in `line` colour (no shimmer animation).
- [ ] Implement `ExploreScreen`: search field (mono, placeholder `SEARCH STATIONS`, clear affordance), map preview card (drawn in Task 10; for now a placeholder with `THE WORLD` and an onClick), four rails with `SectionHeader(title, action = "ALL")`, and `SPIN THE DIAL` as a full-width outlined action. Empty result copy: `NO STATIONS MATCH`.
- [ ] Compose test with a fixture state: typing calls back; a station row shows name and meta; tapping the star calls `onToggleFavourite`; offline badge is visible only when `fromCache`; filter sheet toggles HTTPS and applies.
- [ ] Run: `./gradlew :app:testDebugUnitTest :app:connectedAndroidTest`. Expected green. Screenshot Explore and Library to `/tmp/`.
- [ ] Commit: `feat: add explore, search and library screens`.

### Task 6: Playback service, fallback chain, sleep timer

**Files:**
- Create: `playback/{PlaybackService,PlaybackRepository,PlaybackUiState,PlaybackQueue,StreamResolver,FallbackController,SleepTimer}.kt`; manifest service entry; notification channel.
- Test: `playback/FallbackControllerTest.kt`, `playback/StreamResolverTest.kt`, `playback/SleepTimerTest.kt`, `playback/PlaybackQueueTest.kt`.

**Interfaces — consumes:** `Station`, `Directory`, `LibraryRepository`, `SettingsRepository`.
**Produces:**
```kotlin
data class StreamCandidate(val url: String, val isHls: Boolean)
object StreamResolver { fun candidates(station: Station): List<StreamCandidate> }
sealed interface FallbackAction {
    data class Retry(val delayMs: Long) : FallbackAction
    data object NextCandidate : FallbackAction
    data object GiveUp : FallbackAction
}
class FallbackController(
    private val backoffMs: LongArray = longArrayOf(500, 1500),
) {
    fun reset(candidateCount: Int)
    fun onError(): FallbackAction
}
class SleepTimer(private val scope: CoroutineScope, private val onFade: (Float) -> Unit, private val onStop: () -> Unit) {
    fun start(minutes: Int); fun cancel(): Boolean   // true if a timer was running
}
class PlaybackQueue(stations: List<Station>) {
    val current: Station?; fun advance(): Station?; fun reset(stations: List<Station>)
}
sealed interface PlaybackUiState {
    data object Idle : PlaybackUiState
    data class Tuning(val station: Station) : PlaybackUiState
    data class Buffering(val station: Station) : PlaybackUiState
    data class Playing(val station: Station, val trackTitle: String?) : PlaybackUiState
    data class Retrying(val station: Station, val attempt: Int) : PlaybackUiState
    data class Failed(val station: Station, val next: Station?) : PlaybackUiState
}
class PlaybackRepository(
    context: Context, scope: CoroutineScope,
    directory: Directory, settings: SettingsRepository, library: LibraryRepository,
) {
    val state: StateFlow<PlaybackUiState>
    fun connect()
    fun tune(station: Station, queue: List<Station> = emptyList())
    fun toggle(); fun next(); fun stop()
    fun setSleepTimer(minutes: Int?); fun cancelSleepTimer(): Boolean
}
```

- [ ] Test `StreamResolver`: HTTPS candidates come first, `resolvedUrl` before `url` within the same scheme, deduped, empty when both blank.
- [ ] Test `StreamResolver` with a station whose `resolvedUrl` is HTTP and `url` is HTTPS: the HTTPS URL is the first candidate.
- [ ] Test `FallbackController` with two candidates and backoff `[500, 1500]`: errors produce `Retry(500)`, `Retry(1500)`, `NextCandidate`, `Retry(500)`, `Retry(1500)`, `GiveUp`; `reset` clears attempt state; a single candidate goes `Retry, Retry, GiveUp`.
- [ ] Implement `FallbackController` (pure, no coroutines) and wire tests green.
- [ ] Test `SleepTimer` with virtual time: start(1) fires stop after 60 s; the fade callback receives values from 1.0 down to 0.0 in the final 10 s; cancel prevents stop; starting again replaces the previous timer.
- [ ] Test `PlaybackQueue`: advance walks the list and stops at the end; `reset` restarts; empty queue yields null.
- [ ] Implement `SleepTimer` and `PlaybackQueue`.
- [ ] Implement `PlaybackService : MediaSessionService`: build `ExoPlayer` with `AudioAttributes` music usage and `setWakeMode(C.WAKE_MODE_NETWORK)`; `setHandleAudioBecomingNoisy(true)`; audio focus automatic; `DefaultMediaNotificationProvider.Builder(this).setSmallIcon(R.drawable.ic_stat_mutadio).build()` on a channel `mutadio_playback` named `Playback`, low importance; `MediaSession` with a session activity `PendingIntent` to `MainActivity`. On `tune`: record in library, set `MediaMetadata` (title = station name, artist = current track, artworkUri = favicon), `setMediaItem(MediaItem.fromUri(url))`, prepare/play. `Player.Listener.onPlayerError` drives `FallbackController`: schedule retry, swap candidate, then advance queue; on exhausted, set `Failed` and stop. On `STATE_READY`/`onIsPlayingChanged`, update state. Deviation after final review: do **not** reset fallback on READY or a brief `isPlaying`; refresh only the current candidate's retry budget after 10 s of continuous playback (a fresh tune still resets fully) and never reset `candidateIndex` on recovery, so a flapping stream cannot retry forever or return to a known-dead URL.
- [ ] Implement `PlaybackRepository` over `MediaController` (`SessionToken`, async `buildAsync`), mapping player events to `PlaybackUiState`; on `onMediaMetadataChanged` read `IcyInfo` from `onMetadata` for the track line (fallback to `MediaMetadata.artist`), and expose it to the UI. Sleep-timer calls route to the service; the repository also keeps a local countdown. On app start, resolve `Settings.lastStationId` via `Directory.station(id)` and present it paused in `NOW`; never autoplay. Persist `lastStationId` on every successful tune.
- [ ] Compose mini-player later (Task 7); for now expose the state and verify with `adb logcat` that a known MP3 stream reaches `Playing`.
- [ ] Run unit tests green. Manual smoke: install, search `WREK Atlanta`, tune the 320 kbps stream, confirm audio; press Home, confirm playback continues.
- [ ] Commit: `feat: add background playback with stream fallback and sleep timer`.

### Task 7: Now Playing screen and mini player

**Files:**
- Create: `ui/player/{PlayerViewModel,NowPlayingScreen}.kt`; extend `ui/shell/MiniPlayer.kt`; wire navigation from station taps.
- Test: `ui/player/PlayerViewModelTest.kt`, `app/src/androidTest/java/app/mutadio/ui/player/NowPlayingScreenTest.kt`.

**Interfaces — consumes:** `PlaybackRepository`, `PlaybackUiState` (Task 6), `LibraryRepository` (Task 4), a `visualizer` slot filled in Task 9.
**Produces:**
```kotlin
@Composable fun NowPlayingScreen(
    state: PlaybackUiState, isFavourite: Boolean,
    receiverId: String, visualizer: @Composable (Modifier) -> Unit,
    onTogglePlay: () -> Unit, onToggleFavourite: () -> Unit,
    onSleep: (Int?) -> Unit, onNextReceiver: () -> Unit, onSpin: () -> Unit,
)
@Composable fun MiniPlayer(state: PlaybackUiState, onOpen: () -> Unit, onTogglePlay: () -> Unit)
```

- [ ] Test `PlayerViewModel`: maps `Tuning`/`Buffering` to copy `TUNING…`/`BUFFERING…`; `Playing` with ICY title shows it; `Failed` exposes the next station action; sleep menu 15/30/60/off calls the repository; favourite toggles library state.
- [ ] Implement `PlayerViewModel` combining playback state, library flow and settings.
- [ ] Test the stateless screen: play button calls back and has `contentDescription` `Pause` while playing; meta line shows `COUNTRY · 128 KBPS · MP3`; error state shows `SIGNAL LOST` and `TRY NEXT STATION`; visualizer area has no accessibility node.
- [ ] Implement `NowPlayingScreen`: bordered receiver panel with station initials fallback until Task 9 lands; station name in `title` (max 2 lines, ellipsis), meta micro line, track line prefixed `▸`, transport row with drawn play/pause (Canvas triangle/two bars), star, timer, spin; corner label `RECEIVER / MATRIX` cycles on tap.
- [ ] Implement `MiniPlayer`: 56 dp, left 2 dp accent bar while playing, name + meta, play/pause; opens `player` route; hidden on the player route.
- [ ] Compose tests green; screenshots of playing, buffering and failed states.
- [ ] Commit: `feat: add now playing screen and mini player`.

### Task 8: Visualizer core — PCM tap, FFT, spectrum, synthetic fallback

**Files:**
- Create: `playback/{TapRenderersFactory,TapAudioSink,PcmTap}.kt`, `viz/{Fft,SpectrumAnalyzer,Spectrum,SyntheticSpectrum,VisualizerSource}.kt`; modify `PlaybackService` to use `TapRenderersFactory`.
- Test: `viz/FftTest.kt`, `viz/SpectrumAnalyzerTest.kt`, `playback/PcmConversionTest.kt`, `playback/PcmTapTest.kt`, `viz/VisualizerSourceTest.kt`.

**Interfaces — produces:**
```kotlin
data class PcmFrame(val sampleRateHz: Int, val samples: FloatArray, val capturedAtMs: Long)
class PcmTap {
    fun onFormat(sampleRateHz: Int, channelCount: Int, encoding: Int)
    fun publish(buffer: ByteBuffer, nowMs: Long)
    fun snapshot(nowMs: Long): PcmFrame?
}
object PcmConversion {
    fun mixToMono(buffer: ByteBuffer, encoding: Int, channels: Int, out: FloatArray, outSampleRateHz: Int, inSampleRateHz: Int): Int
}
class Fft(private val size: Int = 1024) { fun magnitudes(input: FloatArray, out: FloatArray) }
data class Spectrum(val bands: FloatArray, val bass: Float, val mid: Float, val treble: Float, val energy: Float, val isSynthetic: Boolean)
class SpectrumAnalyzer(sampleRateHz: Int, bandCount: Int = 48) {
    fun analyze(frame: PcmFrame, nowMs: Long): Spectrum
}
class SyntheticSpectrum(seed: Long = 1) { fun next(nowMs: Long, playing: Boolean): Spectrum }
class VisualizerSource(private val tap: PcmTap, private val synthetic: SyntheticSpectrum) {
    fun spectrum(nowMs: Long, playing: Boolean): Spectrum   // synthetic when last frame older than 2 s
}
```
`SpectrumAnalyzer` and `SyntheticSpectrum` own their `bands` array and return `Spectrum` wrappers over it, so reading at 30 fps does not allocate arrays.

- [ ] Test `PcmConversion`: PCM16 stereo frame with L=0.5/R=-0.5 yields mono ≈ 0; L=R=0.25 yields 0.25; float encoding works; 48 kHz → 24 kHz decimation halves the count; buffer position is unchanged after the call.
- [ ] Test `Fft`: a 1 kHz sine at 48 kHz in a 1024 window peaks at bin 21 (±1); silence yields magnitudes < 1e-4; amplitude doubling doubles the peak magnitude within 2%.
- [ ] Implement `Fft` (radix-2, precomputed Hann window and bit-reversal table, reusable scratch arrays, no per-call allocation after warm-up) and `PcmConversion` (little-endian reads, average channels, box decimation to ≤ 2048 samples).
- [ ] Test `SpectrumAnalyzer`: 1 kHz sine puts maximum band energy between 800–1250 Hz; 60 Hz puts it in the first band; silence decays toward zero over 1 s; values stay in 0..1; `energy` is the RMS of bands.
- [ ] Implement `SpectrumAnalyzer` with log-spaced band edges from 40 Hz to 16 kHz, Hann window, magnitude → dB → normalised 0..1, attack 0.6 / release 0.15 per frame at 30 fps.
- [ ] Test `SyntheticSpectrum` and `VisualizerSource`: synthetic output is deterministic for a seed, never NaN, and changes over time; `VisualizerSource` returns `isSynthetic=true` when the last frame is older than 2000 ms or absent, `false` when fresh.
- [ ] Implement `SyntheticSpectrum` (sum of three detuned sines + seeded noise, smoothed) and `VisualizerSource`.
- [ ] Implement `PcmTap` as the audio-thread/UI-thread bridge: `publish` runs on the audio thread and must not allocate per buffer; hold the latest 2048 mono samples in a preallocated double buffer published through an `AtomicReference`, and let `snapshot` copy into a reused array. If a lock is unavoidable, keep it on the publish side only for pointer swaps. Add a test that concurrent publish/snapshot never returns a torn frame (array length always 2048, values finite).
- [ ] Implement `TapAudioSink : ForwardingAudioSink` overriding `configure(...)` (store rate/channels/encoding) and `handleBuffer(...)` (call `PcmTap.publish` on a duplicate with `SystemClock.elapsedRealtime()`, then delegate). Implement `TapRenderersFactory : DefaultRenderersFactory` overriding `buildAudioSink(...)` to wrap a `DefaultAudioSink`. Note: audio offload is off by default in Media3 1.5.1; keep it off so PCM reaches the sink.
- [ ] Service lifecycle: `onTaskRemoved` keeps playing when the player is playing and calls `stopSelf()` otherwise; `onDestroy` cancels the service scope and releases player/session. Add this to the Task 6 service file.
- [ ] Wire the service: `setRenderersFactory(TapRenderersFactory(...))`; expose `PcmTap` and `VisualizerSource` through `AppGraph` as single instances shared by the service and UI (the service reads the graph from `(application as MutadioApplication).graph`). Add a debug-only overlay (long-press the wordmark) showing `frames/s`, `last frame age`, `synthetic: yes/no`, and `fps` so the tap can be verified on-device.
- [ ] Manual verification: play MP3, AAC and HLS streams; the debug overlay must show frames/s > 0 and `synthetic: no` for MP3/AAC; if an HLS stream bypasses the tap, `synthetic: yes` appears within 2 s and the animation does not glitch. Record which streams behaved how in the commit message.
- [ ] Commit: `feat: tap decoded PCM and analyse a real spectrum`.

### Task 9: Glyph grid and five receivers

**Files:**
- Create: `viz/{GlyphGrid,Receiver,Receivers}.kt`, `ui/player/ReceiverPanel.kt`; replace the Task 7 placeholder.
- Test: `viz/GlyphGridTest.kt`, `viz/ReceiverGoldenTest.kt`; goldens in `app/src/test/resources/goldens/`.

**Interfaces — consumes:** `Spectrum`, `VisualizerSource` (Task 8). **Produces:**
```kotlin
class GlyphGrid(val cols: Int = 48, val rows: Int = 22, val ramp: String = " ·:-=+*#%@") {
    fun clear(); fun put(x: Int, y: Int, level: Float)
    fun putSafe(x: Int, y: Int, level: Float)   // ignores out-of-bounds
    fun toAscii(): String
}
interface Receiver {
    val id: String; val label: String
    fun reset(seed: Long); fun frame(grid: GlyphGrid, spectrum: Spectrum, nowMs: Long)
}
object Receivers {
    val all: List<Receiver>   // matrix, starfield, tunnel, skyline, spectrum
    fun byId(id: String): Receiver
}
@Composable fun ReceiverPanel(source: VisualizerSource, receiverId: String, playing: Boolean, accent: Accent, animate: Boolean, modifier: Modifier = Modifier)
```

- [ ] Test `GlyphGrid`: `put(0,0,1f)` renders `@` at the top-left; out-of-bounds is ignored by `putSafe` and clamped by `put`; `toAscii` has exactly `rows` lines of `cols` characters; level 0 renders a space; ramp is strictly increasing in density.
- [ ] Implement `GlyphGrid` (FloatArray of levels, no allocation in `toAscii` beyond a builder).
- [ ] Implement the five receivers, each 48×22 and deterministic from `reset(seed)`:
  - `matrix`: columns with a falling head (bright `@`), a 4–10 cell trail (`+*#`), speed from `energy`, head brightness from `treble`.
  - `starfield`: 120 stars in 3 depth layers moving outward from centre, speed from `bass`; near stars bright, far ones dim.
  - `tunnel`: concentric rings (`=`/`+`/`-`) with radius pulse from `bass` and angular wobble from `treble`.
  - `skyline`: procedural skyline silhouette on the bottom 8 rows, window lights flicker to `mid` bands, slow parallax from `energy`.
  - `spectrum`: 48 vertical bars mapped from bands, peak caps that fall at 2 cells/s, mirrored faint reflection in the bottom 4 rows.
  All use only `GlyphGrid.putSafe`; no Android imports.
- [ ] Golden test: run each receiver for 10, 45 and 90 frames at 33 ms with a fixed synthetic spectrum, compare `toAscii()` to committed files. Regenerate with `./gradlew :app:testDebugUnitTest -Dmutadio.updateGoldens=true`, forwarding the flag in `app/build.gradle.kts` via `testOptions.unitTests.all { it.systemProperty("mutadio.updateGoldens", System.getProperty("mutadio.updateGoldens") ?: "false") }`. Generate once, eyeball the ASCII, then commit the goldens.
- [ ] Implement `ReceiverPanel`: Compose `Canvas`, background `surface`, 1 dp `line` border, glyph cell size computed as `min(width/48, height/22)`, `Paint` per tone (`dim`, `mid`, `accent`, `bright`) created once, per-glyph `drawText` with the mono `Typeface`. Loop with `withFrameNanos`, cap 30 fps; pause when lifecycle < RESUMED; when `animate=false` (reduced motion or screen off) draw one frame and stop. Show a `SYNTH` micro-label in the corner while `spectrum.isSynthetic` is true, so the fallback is honest. Keep the glyph loop allocation-free (reuse the spectrum arrays and paints). Measure with `adb shell dumpsys gfxinfo app.mutadio`; if a frame exceeds ~12 ms on the emulator, batch glyphs by tone into three row passes.
- [ ] Replace the Now Playing placeholder by passing the panel into its `visualizer` slot: `NowPlayingScreen(..., visualizer = { m -> ReceiverPanel(visualizerSource, settings.receiverId, playing = state is Playing, accent, animate = !settings.reduceMotion, m) })`.
- [ ] Manual: play a bass-heavy and a vocal station; verify the bars move with the music, not the clock. Check battery impact with `adb shell dumpsys batterystats` over 15 min. Screenshots of all five receivers.
- [ ] Commit: `feat: add five spectrum-driven glyph receivers`.

### Task 10: World map — baked dot asset, canvas, clusters

**Files:**
- Create: `tools/bake_world_map.py`, `tools/data/ne_110m_land.geojson`, `app/src/main/assets/world_dots.bin`, `core/geo/*` extensions, `ui/map/{MapViewModel,MapScreen,WorldMapCanvas,StationSheet}.kt`; embed the preview on Explore.
- Test: `core/geo/WorldProjectionTest.kt`, `core/geo/MapSamplerTest.kt`, `app/src/androidTest/java/app/mutadio/ui/map/WorldAssetTest.kt`.

**Interfaces — consumes:** `Geo`, `MapClusters`, `Directory`.
**Produces:**
```kotlin
data class MapViewport(val centerLon: Float = 0f, val centerLat: Float = 0f, val zoom: Float = 1f) // zoom 1..8
object WorldProjection {
    fun normalized(viewport: MapViewport, lat: Double, lon: Double): Pair<Float, Float> // 0..1 in view
    fun cellDeg(zoom: Float): Double
}
class WorldDots(private val bits: ByteArray, val width: Int = 720, val height: Int = 360) {
    fun isLand(x: Int, y: Int): Boolean
    fun dotCount(): Int
    companion object { fun parse(bytes: ByteArray): WorldDots }
}
class MapViewModel(private val directory: Directory, private val settings: SettingsRepository) : ViewModel() {
    val state: StateFlow<MapUiState>
    fun load(); fun setViewport(v: MapViewport); fun select(cellLat: Double, cellLon: Double)
}
data class MapUiState(
    val stations: List<Station> = emptyList(), val clusters: List<StationCluster> = emptyList(),
    val viewport: MapViewport = MapViewport(),
    val loading: Boolean = true, val fromCache: Boolean = false, val error: String? = null,
    val selected: StationCluster? = null,
)
```

- [ ] Download Natural Earth 110m land (public domain) and commit it:
  ```bash
  mkdir -p tools/data
  curl -fsSL -o tools/data/ne_110m_land.geojson https://raw.githubusercontent.com/nvkelso/natural-earth-vector/master/geojson/ne_110m_land.geojson
  ```
- [ ] Write `tools/bake_world_map.py` (stdlib only): parse GeoJSON polygons (including holes, even-odd); for each of 360 half-degree latitude rows compute scanline intersections over every polygon with a bounding-box pre-check; fill 720 half-degree lon cells whose centre is inside; write `MWD1` + uint16 LE width (720) + uint16 LE height (360) + row-major bits (1 = land). Natural Earth splits most geometry at ±180, but Antarctica legitimately touches both edges: clamp such rings to the map edges instead of wrapping them, and log a warning rather than failing. Add `--selftest` asserting Berlin/Sahara/Antarctica are land and mid-Atlantic/mid-Pacific are sea, and print the dot count.
- [ ] Run `python3 tools/bake_world_map.py --input tools/data/ne_110m_land.geojson --output app/src/main/assets/world_dots.bin --selftest`. Expected: exit 0, dot count > 40 000 (equirectangular over-represents Antarctica; record the exact count in the commit), file size 32 408 bytes. Commit the asset.
- [ ] Test `WorldDots.parse`: bad magic/short input throws; sample points match expected land/sea; `dotCount` matches the selftest.
- [ ] Test `WorldProjection`: at zoom 1, lon −180 maps to 0 and +180 to 1; at zoom 2 around lon 0, the visible span is 180°; `cellDeg(1) == 12`, `cellDeg(4) == 3`, clamped at 0.5; panning clamps latitude to ±85 and wraps longitude.
- [ ] Implement `WorldProjection` (equirectangular with viewport) and `MapSampler` (walk the visible dot rect, stride 4 at zoom 1–1.9, 2 at zoom 2–3.9, 1 above, returns screen-space offsets). Tests for stride selection, sample count monotonicity and no duplicates.
- [ ] Implement `MapViewModel`: on `load()` call `directory.mapLayer(filters)` once (cache 24 h), cluster with `MapClusters` at `WorldProjection.cellDeg(zoom)`, and expose `MapUiState`. Recompute clusters when the viewport zoom changes; keep the station list untouched. Log the returned count in debug.
- [ ] Implement `WorldMapCanvas`: draw land dots as 1.4 dp squares in `dim` (alpha 0.55), station clusters as filled circles in `accent` (radius `3 + sqrt(count)` dp, capped 14 dp), tap hit-test nearest cluster within 24 dp, `detectTransformGestures` for pan/zoom, double-tap to zoom. Preview variant on Explore: no gestures, stride 4, height 160 dp, dark `surface` background, with a `TAP TO EXPLORE` micro-label.
- [ ] Implement `StationSheet` (`ModalBottomSheet`, surface tone): cluster cell label (`48.0°N 13.0°E · 12 STATIONS`), rows sorted by distance from cell centre, tap tunes and opens Now Playing.
- [ ] Wire the `map` route in `MutadioNav`, pass `onOpenStation` that calls `playback.tune(station, queue = cluster stations)`, and replace the Explore preview placeholder with the static `WorldMapCanvas` (tap opens `map`).
- [ ] Instrumented `WorldAssetTest`: open the asset via `InstrumentationRegistry`, parse, assert dimensions and five sample points.
- [ ] Manual: pan/zoom with one finger and pinch; tap Berlin, Tokyo and a mid-Pacific cluster; tune from the sheet. Screenshot.
- [ ] Commit: `feat: add dot-matrix world map with station clusters`.

### Task 11: Settings, polish, verification, ship

**Files:**
- Create: `ui/settings/SettingsSheet.kt`, `scripts/{verify.sh,check_background.sh}`, `README.md` polish; modify `MainActivity` for notification permission; app icon.
- Test: no new unit tests; extend `ShellNavigationTest` with the settings sheet.

**Interfaces — consumes:** everything. **Produces:** sideloadable APK at `dist/mutadio-0.1.apk`.

- [ ] Implement `SettingsSheet`: opens from the `SET` action in the top bar as a `ModalBottomSheet`; accent swatches (3 squares), minimum bitrate segmented (OFF/96/128/192), HTTPS-only switch (off allows HTTP-only stations, with a one-line warning about unencrypted streams), reduced-motion switch, receiver picker, `EXPORT LIBRARY` via `ActivityResultContracts.CreateDocument("application/json")`, and About (`Mutadio 0.1 · stations by radio-browser.info · MIT`).
- [ ] Add notification permission: on first `tune()` from the UI, if SDK ≥ 33 and permission is not granted, launch the request; playback starts regardless.
- [ ] Implement the adaptive icon: background `#0A0F0A`, foreground vector of three concentric arcs and a centre dot in `#7CFC9A`; add a monochrome layer. Add `values-v31/themes.xml` splash with the same background and icon.
- [ ] Add `scripts/verify.sh`:
  ```bash
  ./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
  adb install -r app/build/outputs/apk/debug/app-debug.apk
  adb shell am start -n app.mutadio/.MainActivity
  ```
  It must exit non-zero on any failure.
- [ ] Add `scripts/check_background.sh`: tune a station, then `adb shell input keyevent 26`, `adb shell input keyevent 82`, wait 60 s, and assert `adb shell dumpsys media_session` reports a playing session with `state=PlaybackState {state=3`; then `adb shell dumpsys deviceidle force-idle` and assert it still plays after 30 s; then `adb shell dumpsys deviceidle unforce`. Print PASS/FAIL per check.
- [ ] Manual checklist on the emulator and (if the user connects it) the phone:
  - 30 min screen-off playback, notification and lock-screen controls intact;
  - swipe the app from recents, playback continues; pause then swipe, service stops;
  - headphone unplug pauses; Bluetooth play/pause works;
  - dead stream: enable airplane mode mid-stream (or temporarily point a debug station at a dead HTTPS URL); confirm retry → `SIGNAL LOST`; next-station works;
  - airplane mode: Explore shows cached results + offline badge, no crash; playback of an already-buffered stream stops with a clear state;
  - five receivers animate on a real stream; reduced motion freezes them; no animation while screen off;
  - map pan/zoom/tap; a station without coordinates is absent from the map but present in search;
  - font scale 1.3 and TalkBack: every action reachable and labelled; station row reads name then meta.
- [ ] Build release: `./gradlew :app:assembleRelease`; copy `app/build/outputs/apk/release/app-release.apk` to `dist/mutadio-0.1.apk`; `adb install -r dist/mutadio-0.1.apk`.
- [ ] Write the README: what it is, no-ads statement, build prerequisites (JDK 17, SDK 35, Gradle wrapper), commands, how to sideload, where data lives (`filesDir/library.json`, `settings.json`), how to regenerate the map asset, licence/attribution, known limits (station ads, broken streams, HLS tap fallback).
- [ ] Run `scripts/verify.sh` and `scripts/check_background.sh`; paste the outputs in the final report. Capture final screenshots of Explore, Map, Now Playing (each receiver), Library, Settings into `docs/screenshots/`.
- [ ] Commit: `feat: settings, onboarding permission, icons and release verification`.

---

## 6. Definition of Done

- [ ] `./gradlew :app:testDebugUnitTest` green, including goldens and cache/failover/FFT tests.
- [ ] `./gradlew :app:connectedDebugAndroidTest` green on `emulator-5554`.
- [ ] `./gradlew :app:lintDebug` has no error-severity findings.
- [ ] `scripts/check_background.sh` passes all checks.
- [ ] APK builds and installs; the manual checklist in Task 11 is fully ticked.
- [ ] The app makes no network request outside radio-browser mirrors, stream URLs and favicons (verify by code audit and a debug-only OkHttp `EventListener` log).
- [ ] No ads, analytics, accounts, location or microphone permission anywhere in the manifest or dependencies.
- [ ] Design and plan documents are committed; README explains build and known limits.

## 7. Left to the Builder

- The exact glyph shapes inside each receiver are yours; the behaviour, grid size and determinism above are fixed.
- Rail order and "ALL" behaviour; picker layout; the wording of secondary error copy.
- Icon and splash art beyond "three concentric arcs and a centre dot".
- Whether to keep the debug overlay behind long-press in release builds (recommended: buildConfig.DEBUG only).
- Paging strategy for long country lists (100 is enough for v1; a "MORE" button is acceptable).

## 8. Handoff Notes

- The user's phone is not connected; work against `emulator-5554` first. Deliver the APK path and ask them to connect the phone for `adb install -r`.
- If a Media3 1.5.1 signature differs from this plan (especially `buildAudioSink`, `ForwardingAudioSink`, `AudioSink.handleBuffer`, `configure`), adapt to the installed version and note it in the commit; do not downgrade or rewrite the architecture.
- Keep the directory client's `User-Agent` and rate limit even while debugging; radio-browser blocks anonymous scrapers.
- When in doubt about the interface, the design in §1 wins; when in doubt about a value, the tables and pins in this document win.
