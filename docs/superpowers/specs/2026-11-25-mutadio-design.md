# Mutadio — Design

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

