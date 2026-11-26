#!/usr/bin/env bash
# Automate background-playback checks on the attached debug device.
#
# The debug build accepts two launch extras (see MainActivity): a station name
# and an HTTP(S) stream URL. They are read only when BuildConfig.DEBUG is true,
# so release builds never expose this hook. The station uses the reserved id
# app.mutadio.debug-background-test, which PlaybackService treats as ephemeral:
# it is never recorded in the library or persisted as the last station, so this
# check leaves Explore, Library and Settings untouched.
#
# Preconditions are asserted, not assumed: the script waits for
# mWakefulness=Asleep before the 60 s screen-off check and for
# mForceIdle=true + mState=IDLE before the 30 s doze check. It deliberately
# does NOT send KEYCODE_MENU (82); MENU wakes the screen and would invalidate
# the screen-off check.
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

wakefulness() {
    "$ADB" shell dumpsys power 2>/dev/null |
        tr -d '\r' |
        sed -n 's/^[[:space:]]*mWakefulness=//p' |
        head -n 1
}

is_asleep() { [[ "$(wakefulness)" == "Asleep" ]]; }

wait_for_asleep() {
    local timeout=$1
    local deadline=$((SECONDS + timeout))
    while (( SECONDS < deadline )); do
        if is_asleep; then
            return 0
        fi
        sleep 1
    done
    is_asleep
}

is_forced_idle() {
    local dump
    dump=$("$ADB" shell dumpsys deviceidle 2>/dev/null | tr -d '\r')
    grep -qE 'mForceIdle=true' <<<"$dump" &&
        grep -qE 'mState=IDLE([[:space:]]|$)' <<<"$dump"
}

wait_for_forced_idle() {
    local timeout=$1
    local deadline=$((SECONDS + timeout))
    while (( SECONDS < deadline )); do
        if is_forced_idle; then
            return 0
        fi
        sleep 1
    done
    is_forced_idle
}

if wait_until_playing 30; then
    pass "playing after launch (state=3)"
else
    fail "playing after launch (state=3)"
fi

# Screen off: KEYCODE_SLEEP (223), not power (26), because 26 is a toggle and
# could turn an already-off screen back on. Poll the actual wakefulness.
screen_asleep=0
if is_asleep; then
    screen_asleep=1
    pass "screen asleep precondition (already asleep)"
else
    "$ADB" shell input keyevent 223
    if wait_for_asleep 10; then
        screen_asleep=1
        pass "screen asleep precondition (mWakefulness=Asleep)"
    else
        fail "screen asleep precondition (mWakefulness=$(wakefulness))"
    fi
fi

if (( screen_asleep )); then
    printf '  screen off; waiting 60 s...\n'
    sleep 60
    screen_still_asleep=0
    if is_asleep; then
        screen_still_asleep=1
        pass "screen stayed asleep for 60 s"
    else
        fail "screen stayed asleep for 60 s (mWakefulness=$(wakefulness))"
    fi
    if (( screen_still_asleep )); then
        if is_playing; then
            pass "playing after 60 s with the screen off"
        else
            fail "playing after 60 s with the screen off"
        fi
    else
        printf 'SKIP  playing after 60 s with the screen off (screen woke up)\n'
    fi
else
    printf 'SKIP  playing after 60 s with the screen off (screen precondition failed)\n'
fi

# Doze/idle: do not swallow force-idle's status, and wait for the device to
# actually report forced idle before claiming the 30 s check.
idle_ok=0
force_output=$("$ADB" shell dumpsys deviceidle force-idle 2>&1) || force_status=$?
force_status=${force_status:-0}
if (( force_status != 0 )); then
    fail "device idle precondition (force-idle exited $force_status: ${force_output//$'\n'/ })"
elif wait_for_forced_idle 10; then
    idle_ok=1
    pass "device idle precondition (mForceIdle=true, mState=IDLE)"
else
    fail "device idle precondition (force-idle did not reach mForceIdle=true + mState=IDLE; output: ${force_output//$'\n'/ })"
fi

if (( idle_ok )); then
    printf '  forced idle; waiting 30 s...\n'
    sleep 30
    idle_still=0
    if is_forced_idle; then
        idle_still=1
        pass "device stayed in forced idle for 30 s"
    else
        fail "device stayed in forced idle for 30 s"
    fi
    if (( idle_still )); then
        if is_playing; then
            pass "playing after 30 s in device idle"
        else
            fail "playing after 30 s in device idle"
        fi
    else
        printf 'SKIP  playing after 30 s in device idle (device left idle)\n'
    fi
else
    printf 'SKIP  playing after 30 s in device idle (idle precondition failed)\n'
fi

"$ADB" shell dumpsys deviceidle unforce >/dev/null 2>&1 || true

printf '== %d failure(s) ==\n' "$failures"
if (( failures > 0 )); then
    exit 1
fi
exit 0
