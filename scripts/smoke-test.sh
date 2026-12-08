#!/bin/sh
# Installs the debug APK on the Compose emulator, launches MainActivity,
# verifies it is in the foreground and stores a screenshot + logcat.
set -eu

ADB_SERIAL="${ADB_SERIAL:-emulator:5555}"
APP_PACKAGE="${APP_PACKAGE:-com.newmitra.electric}"
APP_ACTIVITY="${APP_ACTIVITY:-.MainActivity}"
APK="${APK:-/artifacts/app-debug.apk}"
OUTPUT_DIR="${OUTPUT_DIR:-/artifacts-out}"
BOOT_TIMEOUT="${BOOT_TIMEOUT:-300}"

log() {
    printf '[smoke] %s\n' "$*"
}

fail() {
    printf '[smoke] ERROR: %s\n' "$*" >&2
    exit 1
}

[ -f "$APK" ] || fail "APK not found at $APK (run 'make docker-apk' first)"
mkdir -p "$OUTPUT_DIR"

adb start-server >/dev/null 2>&1 || true

log "Connecting to emulator at $ADB_SERIAL"
deadline=$(( $(date +%s) + BOOT_TIMEOUT ))
while :; do
    adb connect "$ADB_SERIAL" >/dev/null 2>&1 || true
    if [ "$(adb -s "$ADB_SERIAL" get-state 2>/dev/null || true)" = "device" ]; then
        break
    fi
    [ "$(date +%s)" -lt "$deadline" ] || fail "emulator was not reachable within ${BOOT_TIMEOUT}s"
    sleep 3
done

log "Waiting for Android to finish booting"
while [ "$(adb -s "$ADB_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" != "1" ]; do
    [ "$(date +%s)" -lt "$deadline" ] || fail "Android did not boot within ${BOOT_TIMEOUT}s"
    sleep 3
done

log "Installing $APK"
if ! adb -s "$ADB_SERIAL" install -r -t "$APK" > "$OUTPUT_DIR/install.txt" 2>&1; then
    cat "$OUTPUT_DIR/install.txt" >&2
    fail "APK installation failed"
fi
cat "$OUTPUT_DIR/install.txt"

adb -s "$ADB_SERIAL" logcat -c >/dev/null 2>&1 || true
adb -s "$ADB_SERIAL" shell am force-stop "$APP_PACKAGE" >/dev/null 2>&1 || true

log "Launching $APP_PACKAGE/$APP_ACTIVITY"
start_output="$(adb -s "$ADB_SERIAL" shell am start -W -n "$APP_PACKAGE/$APP_ACTIVITY" 2>&1 || true)"
printf '%s\n' "$start_output"
printf '%s\n' "$start_output" > "$OUTPUT_DIR/launch.txt"
printf '%s\n' "$start_output" | grep -qE 'Status: ok|Complete' \
    || fail "MainActivity did not launch"

log "Checking the foreground window"
focus=""
focus_deadline=$(( $(date +%s) + 30 ))
while [ "$(date +%s)" -lt "$focus_deadline" ]; do
    focus="$(adb -s "$ADB_SERIAL" shell dumpsys window 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' || true)"
    if printf '%s\n' "$focus" | grep -q "$APP_PACKAGE"; then
        break
    fi
    focus=""
    sleep 2
done
printf '%s\n' "$focus"
[ -n "$focus" ] || fail "app is not the focused window"

log "Saving screenshot and logcat to $OUTPUT_DIR"
adb -s "$ADB_SERIAL" exec-out screencap -p > "$OUTPUT_DIR/screenshot.png" 2>/dev/null || true
adb -s "$ADB_SERIAL" logcat -d > "$OUTPUT_DIR/logcat.txt" 2>&1 || true

if grep -q "FATAL EXCEPTION" "$OUTPUT_DIR/logcat.txt"; then
    grep -A 20 "FATAL EXCEPTION" "$OUTPUT_DIR/logcat.txt" >&2 || true
    fail "app crashed during launch"
fi

log "PASS: app installed, launched and is running"
