#!/usr/bin/env bash
# Runs on a booted emulator: the device tests, then a first start of the minified app.
# Fails when fewer tests finished than config/min-device-tests.txt asks for, so an empty run can't pass.
# Usage: run_device_tests.sh
#        run_device_tests.sh --count <results-folder>   only counts, needs no emulator
set -euo pipefail
cd "$(dirname "$0")/.."

count() {
  local ran=0 suite tests skipped minimum
  minimum=$(tr -d '[:space:]' < config/min-device-tests.txt)
  while IFS= read -r file; do
    suite=$(grep -m1 -oE '<testsuite [^>]*>' "$file" || true)
    tests=$(sed -nE 's/.* tests="([0-9]+)".*/\1/p' <<<"$suite")
    skipped=$(sed -nE 's/.* skipped="([0-9]+)".*/\1/p' <<<"$suite")
    ran=$((ran + ${tests:-0} - ${skipped:-0}))
  done < <(find "$1" -name 'TEST-*.xml' 2>/dev/null)
  echo "$ran device tests finished, at least $minimum expected"
  [ "$ran" -ge "$minimum" ] || { echo "FAIL: too few device tests" >&2; return 1; }
}

if [ "${1:-}" = "--count" ]; then
  count "$2"
  exit
fi

out="build/device"
rm -rf "$out"
mkdir -p "$out/ui-screens"
# From here on a failure belongs to the app or the tests, not to the emulator, so CI doesn't try again.
touch "$out/started"

status=0
rm -rf app/build/outputs/androidTest-results/connected
./gradlew :app:connectedDebugAndroidTest || status=1
count app/build/outputs/androidTest-results/connected || status=1
find app/build/outputs/connected_android_test_additional_output -name '*.png' \
  -exec cp {} "$out/ui-screens/" \; 2>/dev/null || true

# Minifying can break code that the debug app runs happily, so the minified app has to start too.
# Step P4.11 replaces this with scripts/smoke.py.
package="app.cliptiffin.preview"
./gradlew :app:assemblePreview -PsmokeAbi=x86_64
adb install -r app/build/outputs/apk/preview/app-preview.apk
adb logcat -c
adb shell am start -W -n "$package/app.cliptiffin.MainActivity" | tee "$out/start.txt"
sleep 5
adb exec-out screencap -p > "$out/ui-screens/minified-start.png"
adb logcat -d -b crash > "$out/crash.txt"
if ! grep -q "Status: ok" "$out/start.txt" || ! adb shell pidof "$package" >/dev/null; then
  echo "FAIL: the minified app doesn't stay open" >&2
  cat "$out/crash.txt" >&2
  status=1
fi

exit "$status"
