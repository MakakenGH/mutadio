# Mutadio

A quiet, ad-free internet radio for Android with a terminal-inspired, phosphor
interface. One screen deep: explore the world's stations, save the ones you love,
and listen with the screen off.

This commit is the foundation: build system, terminal design system, and the
navigable app shell. The directory client, playback service, visualizer and map
land in later tasks.

## Build

Prerequisites: JDK 17 and Android SDK 35. Point `local.properties` at the SDK
(`sdk.dir=/path/to/Android/Sdk`); the Gradle wrapper is committed.

```bash
./gradlew :app:assembleDebug
./gradlew :app:installDebug
./gradlew :app:connectedDebugAndroidTest   # emulator or device attached
```

`./gradlew --version` reports Gradle 8.9 on JVM 17.

Testing note: the test-only Espresso pin is `3.8.0-alpha04` instead of the planned
`3.6.1`. The API 37 emulator removed `InputManager.getInstance()`, which Espresso
3.6.1 reflects during Compose's idle synchronization; 3.8 uses the public
`getSystemService` path. All other versions remain at the approved pins.

## Design

The approved design and implementation plan live in:

- `docs/superpowers/specs/2026-11-25-mutadio-design.md`
- `docs/superpowers/plans/2026-11-25-mutadio-android.md`

The three palettes are green (default), amber and ice. Type is JetBrains Mono,
bundled under the SIL Open Font License; see `NOTICE-JetBrainsMono.txt` and
`app/src/main/assets/licenses/JetBrainsMono-OFL.txt`.

## Principles

No ads, no accounts, no analytics, no telemetry, no push, no onboarding.
Network access is reserved for the radio-browser directory, stream URLs and
station favicons. All data stays on the device.

## Licence

MIT. See `LICENSE`.
