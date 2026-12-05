#!/usr/bin/env bash
# Installs the app (the APK given, or the debug one) on a running emulator, opens it and fails if it
# crashes in the first 20 seconds.
set -euo pipefail
apk=${1:-$(ls app/build/outputs/apk/debug/*.apk | head -1)}
adb install -r "$apk"
# Allow notifications first, so the permission prompt doesn't cover the screenshot.
adb shell pm grant dev.pyo.app android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am start -W -n dev.pyo.app/.MainActivity
sleep 20
if adb logcat -d -b crash | grep -q "dev.pyo.app"; then
  echo "The app crashed:"
  adb logcat -d -b crash
  exit 1
fi
if ! adb shell pidof dev.pyo.app >/dev/null; then
  echo "The app isn't running after launch."
  adb logcat -d -t 200
  exit 1
fi
mkdir -p screenshots
adb exec-out screencap -p > "screenshots/$(basename "$apk" .apk).png"
echo "The app opened and kept running."
