#!/usr/bin/env bash
# Checks the release APK that Gradle builds: the right app, one ABI, small enough and unsigned.
# The owner's key is used later and elsewhere (release plan section 8), so any signature here is a
# mistake, and the public preview key would be the worst one.
# Usage: check_release_apk.sh <apk> <max-bytes>
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
# shellcheck source=scripts/apk_tools.sh
. "$here/apk_tools.sh"

apk="$1"
max_bytes="$2"
[ -f "$apk" ] || fail "no file $apk"

id=$(apk_field "$apk" name)
[ "$id" = "app.cliptiffin" ] || fail "application id is '$id'"

abis=$(apk_abis "$apk")
[ "$abis" = "arm64-v8a" ] || fail "ABIs are '$abis', expected only arm64-v8a"

bytes=$(stat -c %s "$apk")
[ "$bytes" -le "$max_bytes" ] || fail "$bytes bytes is over the limit of $max_bytes"

if answer=$("$tools/apksigner" verify --print-certs "$apk" 2>&1); then
  ! grep -qi "$preview_certificate" <<<"$answer" || fail "the release app is signed with the public preview key"
  fail "the release app is signed, but Gradle must leave it unsigned"
fi
grep -q "DOES NOT VERIFY" <<<"$answer" || fail "apksigner gave no answer: $answer"

echo "OK: $id $(apk_field "$apk" versionName) ($(apk_field "$apk" versionCode)), $abis, $bytes bytes, unsigned"
