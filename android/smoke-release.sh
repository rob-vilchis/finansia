#!/usr/bin/env bash
# Installs the release build on the running emulator and opens it for real:
# no test doubles, talking to Finansia's own sign-in service. Fails on a crash.
set -euo pipefail
cd "$(dirname "$0")"
out=app/build/outputs/connected_android_test_additional_output/release
apk=app/build/outputs/apk/release
mkdir -p "$out"
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
"$tools/apksigner" sign --ks ~/.android/debug.keystore --ks-pass pass:android \
  --out "$apk/smoke.apk" "$apk/app-release-unsigned.apk"
adb uninstall app.finansia >/dev/null 2>&1 || true
adb install "$apk/smoke.apk"
adb logcat -c
adb shell am start -W -n app.finansia/.MainActivity
sleep 10
adb exec-out screencap -p > "$out/20-release.png"
read -r x y < <(
  adb exec-out uiautomator dump /dev/tty | tr '>' '\n' | grep 'text="Entrar"' |
    sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' |
    awk '{print int(($1+$3)/2), int(($2+$4)/2)}'
) || true
if [ -n "${x:-}" ]; then
  adb shell input tap "$x" "$y"
  sleep 15
  adb exec-out screencap -p > "$out/21-release-entrar.png"
fi
adb logcat -d -t 400 | grep -iE 'clerk|AndroidRuntime|app\.finansia' | tail -40 || true
if adb logcat -d | grep -q 'FATAL EXCEPTION'; then
  echo "The release build crashed" >&2
  exit 1
fi
adb shell pidof app.finansia
