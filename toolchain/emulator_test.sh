#!/usr/bin/env bash
# Installs the APK on the running emulator, launches it and checks it stays alive.
APK=$1; PKG=$2; OUT=$3
set -x
adb install -r "$APK" 2>&1 | tee "$OUT/emulator.txt"
adb logcat -c
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
sleep 25
PID=$(adb shell pidof "$PKG" | tr -d '\r')
adb exec-out screencap -p > "$OUT/screen.png" || true
adb logcat -d | grep -E "cocos|MyGame|AndroidRuntime|DEBUG|libc|FATAL|$PKG" | tail -150 >> "$OUT/emulator.txt"
echo "PID=$PID" | tee -a "$OUT/emulator.txt"
[ -n "$PID" ]
