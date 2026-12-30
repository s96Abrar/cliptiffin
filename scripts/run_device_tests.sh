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

# The API 29 emulator can leave its crash reporter behind, which keeps the output open: the job then waits until it is
# cut off, although everything has passed.
# On CI it gets a minute to close and is then ended. Elsewhere it may be somebody's own emulator.
# shellcheck disable=SC2329  # the trap calls it
end_emulator() {
  if [ -n "${CI:-}" ]; then
    setsid nohup bash -c 'sleep 60; pkill -9 qemu-system; pkill -9 netsimd; pkill -9 crashpad' >/dev/null 2>&1 </dev/null &
  fi
}
trap end_emulator EXIT

if [ "${DEVICE_JOB:-tests}" = rehearsal ]; then
  scripts/run_rehearsal.sh "$out/ui-screens"
  exit
fi

# Says which test hangs, and what the app's threads wait for. Without it the job only runs out of time.
hang_report() {
  echo "FAIL: the device tests still run after $1. Last tests:"
  adb logcat -d -v time TestRunner:I '*:S' | tail -8
  local pid
  pid=$(adb shell pidof app.cliptiffin.debug | tr -d '\r')
  adb shell run-as app.cliptiffin.debug kill -3 "$pid"
  sleep 5
  adb root >/dev/null
  sleep 5
  # shellcheck disable=SC2016
  adb shell 'cat /data/anr/$(ls -t /data/anr | head -1)' \
    | awk 'BEGIN { RS = "" } /^"(main|Instr|binder:|DefaultDispatcher)/' | grep -vE '^  \|' | cut -c1-200 | head -260
}


status=0
rm -rf app/build/outputs/androidTest-results/connected
(set +e; sleep 600; hang_report "10 minutes") &
watcher=$!
timeout 690 ./gradlew :app:connectedDebugAndroidTest || status=1
kill "$watcher" 2>/dev/null || true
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
