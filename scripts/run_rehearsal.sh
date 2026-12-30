#!/usr/bin/env bash
# The rehearsal on a booted emulator: an update, the signed release app next to the preview app, and the speed.
# Every part runs, also after one failed. Started by run_device_tests.sh. Usage: run_rehearsal.sh <folder for pictures>
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1

pictures="$1"
apps=build/rehearsal
preview=app.cliptiffin.preview
failed=()
tags=$(git tag)

echo "== An update over the app before =="
python3 scripts/upgrade_test.py "$apps/old.apk" "$apps/new.apk" "$preview" "$pictures/upgrade" || failed+=(upgrade)

echo "== The release app, signed with a key of these minutes, next to the preview app =="
{ scripts/rehearse_release.sh "$apps/release-unsigned.apk" "$apps/signed.apk" &&
  python3 scripts/smoke.py "$apps/signed.apk" app.cliptiffin "$pictures/release"; } || failed+=(release)

echo "== Speed =="
python3 scripts/perf.py "$apps/new.apk" "$preview" "$pictures/speed" || failed+=(speed)

left=$(find "${RUNNER_TEMP:-/tmp}" "${TMPDIR:-/tmp}" build -name 'throwaway.p12' 2>/dev/null)
[ -z "$left" ] || failed+=("the rehearsal key was left behind")
[ "$(git tag)" = "$tags" ] || failed+=("the rehearsal made a tag")

[ ${#failed[@]} -eq 0 ] || { printf 'FAIL: %s\n' "${failed[@]}" >&2; exit 1; }
echo "Rehearsal passed"
