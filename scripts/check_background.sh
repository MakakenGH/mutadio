#!/usr/bin/env bash
# Automate background-playback checks on the attached debug device.
#
# The debug build accepts two launch extras (see MainActivity): a station name
# and an HTTP(S) stream URL. They are read only when BuildConfig.DEBUG is true,
# so release builds never expose this hook.
#
# Usage:
#   scripts/check_background.sh
#   MUTADIO_TEST_STREAM=https://example.test/stream.mp3 scripts/check_background.sh
#
# Build/install the debug APK first (scripts/verify.sh does this).
set -euo pipefail

cd "$(dirname "$0")/.."

ADB=${ADB:-adb}
PACKAGE=app.mutadio
APK=app/build/outputs/apk/debug/app-debug.apk
STREAM=${MUTADIO_TEST_STREAM:-https://ice1.somafm.com/groovesalad-128-mp3}
STATION_NAME=${MUTADIO_TEST_NAME:-MUTADIO-BACKGROUND-TEST}

failures=0

pass() { printf 'PASS  %s\n' "$1"; }
fail() {
    printf 'FAIL  %s\n' "$1"
    failures=$((failures + 1))
}

cleanup() {
    "$ADB" shell dumpsys deviceidle unforce >/dev/null 2>&1 || true
}
trap cleanup EXIT INT TERM

if [[ ! -f "$APK" ]]; then
    printf 'ERROR debug APK missing: %s (run scripts/verify.sh first)\n' "$APK" >&2
    exit 2
fi

printf '== Mutadio background playback check ==\n'
printf 'stream: %s\n' "$STREAM"

"$ADB" wait-for-device
"$ADB" install -r "$APK"

sdk=$("$ADB" shell getprop ro.build.version.sdk | tr -d '\r')
if [[ "${sdk:-0}" -ge 33 ]]; then
    "$ADB" shell pm grant "$PACKAGE" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
fi

# A clean service start makes the media-session state unambiguous.
"$ADB" shell am force-stop "$PACKAGE"
"$ADB" shell am start -W \
    -n "$PACKAGE/.MainActivity" \
    --es app.mutadio.debug.STATION_NAME "$STATION_NAME" \
    --es app.mutadio.debug.STREAM_URL "$STREAM" >/dev/null

# True when the app's MediaSession reports PLAYING (PlaybackState state 3).
is_playing() {
    "$ADB" shell dumpsys media_session 2>/dev/null |
        tr -d '\r' |
        awk '
            /package=app\.mutadio/ { app_line = NR }
            /state=PlaybackState/ && app_line && NR - app_line <= 12 {
                if ($0 ~ /state=(3|PLAYING\(3\))/) playing = 1
                app_line = 0
            }
            END { exit playing ? 0 : 1 }
        '
}

wait_until_playing() {
    local timeout=$1
    local deadline=$((SECONDS + timeout))
    while (( SECONDS < deadline )); do
        if is_playing; then
            return 0
        fi
        sleep 1
    done
    is_playing
}

if wait_until_playing 30; then
    pass "playing after launch (state=3)"
else
    fail "playing after launch (state=3)"
fi

# Screen off: the media session must keep PLAYING for 60 seconds.
"$ADB" shell input keyevent 26
printf '  screen off; waiting 60 s...\n'
sleep 60
if is_playing; then
    pass "playing after 60 s with the screen off"
else
    fail "playing after 60 s with the screen off"
fi

# Doze/idle: force the device into idle for 30 seconds. The trap always
# unforces, including on failure or interrupt.
"$ADB" shell dumpsys deviceidle force-idle >/dev/null 2>&1 || true
printf '  forced idle; waiting 30 s...\n'
sleep 30
if is_playing; then
    pass "playing after 30 s in device idle"
else
    fail "playing after 30 s in device idle"
fi
"$ADB" shell dumpsys deviceidle unforce >/dev/null 2>&1 || true

printf '== %d failure(s) ==\n' "$failures"
if (( failures > 0 )); then
    exit 1
fi
exit 0
