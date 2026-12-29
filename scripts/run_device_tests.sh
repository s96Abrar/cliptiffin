#!/usr/bin/env bash
# Runs on a booted emulator: the device tests, then a first start of the minified app.
# Fails when fewer tests finished than config/min-device-tests.txt asks for, so an empty run can't pass.
# Usage: run_device_tests.sh
#        run_device_tests.sh --count <results-folder>   only counts, needs no emulator
set -euo pipefail
cd "$(dirname "$0")/.."

count() {
  local ran minimum
  minimum=$(tr -d '[:space:]' < config/min-device-tests.txt)
  # Failures go to stderr, so that the log alone says what broke.
  ran=$(python3 -I scripts/device_results.py "$1")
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
if [ "$status" -ne 0 ]; then
  # When Android ends the whole test run, no test can say why.
  adb logcat -d -v time ActivityManager:I ActivityTaskManager:I lowmemorykiller:I AndroidRuntime:E DEBUG:F libc:F '*:S' \
    | grep -E 'app\.cliptiffin|AndroidRuntime|DEBUG|libc' | cut -c1-300 | tail -80 || true
fi
find app/build/outputs/connected_android_test_additional_output \( -name '*.png' -o -name '*.txt' \) \
  -exec cp {} "$out/ui-screens/" \; 2>/dev/null || true

# Minifying can break code that the debug app runs happily, so the minified app has to start too.
./gradlew :app:assemblePreview -PsmokeAbi=x86_64
python3 scripts/smoke.py app/build/outputs/apk/preview/app-preview.apk app.cliptiffin.preview "$out/ui-screens" || status=1

exit "$status"
