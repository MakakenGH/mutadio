# Mutadio

A quiet, ad-free internet radio for Android with a terminal-inspired phosphor
interface. Explore the world's stations by country, language or genre, spin the
dial, keep favourites, and listen with the screen off.

Mutadio is **local-only**: no ads, no accounts, no analytics, no telemetry, no
push. Network access is reserved for the radio-browser.info directory, stream
URLs and station favicons. Favourites, recents and settings live in JSON files
on the device and are not backed up to the cloud.

## Requirements

- JDK 17
- Android SDK 35 with build-tools (the app targets API 35, minSdk 26)
- An Android device or emulator with `adb`

Gradle is not required globally: the Gradle 8.9 wrapper is committed. Point
`local.properties` at the SDK:

```properties
sdk.dir=/path/to/Android/Sdk
```

## Build and test

```bash
./gradlew --no-daemon :app:testDebugUnitTest     # JVM tests
./gradlew --no-daemon :app:lintDebug             # Android lint
./gradlew --no-daemon :app:assembleDebug         # debug APK
./gradlew --no-daemon :app:connectedDebugAndroidTest  # device/emulator
./gradlew --no-daemon :app:assembleRelease       # signed-with-debug release
```

`./gradlew --version` reports Gradle 8.9 on JVM 17.

## Install / sideload

With a device or emulator connected:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r dist/mutadio-0.1.apk
adb shell am start -n app.mutadio/.MainActivity
```

The release APK at `dist/mutadio-0.1.apk` is signed with the debug keystore for
personal sideloading only; it is not a Play Store artefact. On a phone, allow
"install unknown apps" for the file manager or `adb` host that performs the
install. Current artefact: 10,762,055 bytes, SHA-256
`f6b3ba0efab1977aa5b27bb9100b1ef89cbe1f23156b5ed7b3ac6c8c317c1df1`.

## Where data lives

All user data is app-private under `filesDir` (usually
`/data/data/app.mutadio/files/`):

- `filesDir/library.json` — favourites and the 30 most recent stations.
- `filesDir/settings.json` — accent, minimum bitrate, HTTPS-only, reduced
  motion, receiver style and the last tuned station.
- Cache data and the HTTP cache live under `cacheDir` and can be cleared by the
  system at any time. Directory requests force the network: the app's own TTL
  cache is the only stale source used for the offline badge.

`android:allowBackup="false"` plus `res/xml/data_extraction_rules.xml` keeps
these files out of Android cloud backup and device-to-device transfer.
Uninstalling the app removes them. `EXPORT LIBRARY` in Settings writes the
library JSON to a destination you choose with the system document picker.

## Verification scripts

`scripts/verify.sh` builds, unit-tests, lints, installs and launches the debug
app. It uses `set -euo pipefail`, so any failing step exits non-zero:

```bash
scripts/verify.sh
```

`scripts/check_background.sh` automates background playback on the attached
device. It installs the debug APK, grants POST_NOTIFICATIONS when applicable,
force-stops and launches the app with a debug-only station/stream intent,
checks the MediaSession reports `state=3` (playing), turns the screen off for
60 seconds, then forces device idle for 30 seconds and checks again. It prints
PASS/FAIL per check and exits non-zero on failure.

```bash
scripts/verify.sh            # build/install first
scripts/check_background.sh
MUTADIO_TEST_STREAM=https://example.test/stream.mp3 scripts/check_background.sh
```

The launch extras (`app.mutadio.debug.STATION_NAME` and
`app.mutadio.debug.STREAM_URL`) are read only when `BuildConfig.DEBUG` is true;
release builds ignore them. The script's default stream is SomaFM Groove Salad
(`https://ice1.somafm.com/groovesalad-128-mp3`), a public MP3 stream. The debug
station uses the reserved id `app.mutadio.debug-background-test`; the service
never records it in the library or persists it as the last station, so running
the check does not pollute Explore, Library or Settings.

## Map data

The dot-matrix world is baked from Natural Earth 1:110m land into
`app/src/main/assets/world_dots.bin` (720 x 360 half-degree cells, 85,959 land
dots, 32,408 bytes). Regenerate it with Python 3 (standard library only):

```bash
python3 tools/bake_world_map.py \
  --input tools/data/ne_110m_land.geojson \
  --output app/src/main/assets/world_dots.bin \
  --selftest
```

See `tools/data/README.md` for provenance.

## Design and implementation

The approved design and plan are committed under `docs/superpowers/`:

- `docs/superpowers/specs/2026-11-25-mutadio-design.md`
- `docs/superpowers/plans/2026-11-25-mutadio-android.md`

The interface uses three phosphor palettes (green, amber, ice) and JetBrains
Mono. Every icon and receiver glyph is drawn in code; there are no Material
icon fonts, no shadows, no gradients and no dynamic colour.

## Licence and attribution

- Mutadio source: MIT. See `LICENSE`.
- JetBrains Mono: SIL Open Font License 1.1. See `NOTICE-JetBrainsMono.txt` and
  `app/src/main/assets/licenses/JetBrainsMono-OFL.txt`.
- Natural Earth land data: public domain
  (https://www.naturalearthdata.com/about/terms-of-use/), via
  `nvkelso/natural-earth-vector`.
- Station directory: radio-browser.info, community infrastructure. Requests
  identify as `Mutadio/0.1 (Android)` and are spaced at least 300 ms apart.

## Known limits

- **Station ads**: many broadcasters insert their own ads. Mutadio has no ads
  and does not strip or re-encode stream audio.
- **Broken streams**: a station marked OK can still be offline. Mutadio retries,
  tries fallback URLs, then shows `SIGNAL LOST` with a next-station action.
  Retry budgets refresh only after 10 seconds of continuous playback, so a
  flapping stream cannot retry forever or fall back to a known-dead URL. There
  is no guarantee every directory entry plays.
- **Controller access**: only the system media controller and Mutadio's own
  same-package/same-UID controller receive playback commands. Third-party apps
  can observe the session but cannot tune, prepare or play a station.
- **HTTP streams**: hidden by default (`HTTPS ONLY`). Turning HTTPS-only off
  allows HTTP-only stations; those streams are public but unencrypted.
- **HLS and the visualizer**: HLS playback is supported. On some HLS streams
  the PCM tap cannot see decoded audio, so the receiver honestly switches to
  synthetic motion (`SYNTH`).
- **ICY metadata**: the current-track line appears only when a station sends
  ICY metadata. Many stations send none.
- **Directory outages**: cached results are shown with
  `DIRECTORY UNREACHABLE · SHOWING CACHED`; the map and search may be stale
  until the directory returns.
- **Doze and OEM battery policies**: playback holds a foreground media service
  and a wake lock. Aggressive OEM battery managers can still stop background
  audio; exempt Mutadio from battery optimisation if that happens.
- **Local only**: no accounts, cloud sync, alarms, widgets, Android Auto or
  listening history beyond the 30 recent stations.
- **Test dependency note**: the test-only Espresso pin is `3.8.0-alpha04`
  instead of the planned `3.6.1`, because the API 37 emulator removed
  `InputManager.getInstance()`. Runtime pins are unchanged.
