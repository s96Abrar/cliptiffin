#!/usr/bin/env bash
# Signs a release APK. Without --key it is a rehearsal: a key made for these minutes signs it, and goes with its folder.
# With --key the owner's key signs it; the password comes from RELEASE_KEY_PASSWORD, or apksigner asks for it.
# Prints nothing of the key or the password.
# Usage: rehearse_release.sh <unsigned.apk> <signed.apk> [--key <file.p12>]
set -euo pipefail
umask 077
here=$(cd "$(dirname "$0")" && pwd)
# shellcheck source=scripts/apk_tools.sh
. "$here/apk_tools.sh"

[ $# -eq 2 ] || { [ $# -eq 4 ] && [ "$3" = --key ]; } || fail "usage: rehearse_release.sh <unsigned.apk> <signed.apk> [--key <file.p12>]"
in="$1"
out="$2"
key="${4:-}"
[ -f "$in" ] || fail "no file $in"
[ $# -eq 2 ] || [ -f "$key" ] || fail "no key file"

# Everything about the app is checked before a key is touched.
id=$(apk_field "$in" name)
[ "$id" = "app.cliptiffin" ] || fail "application id is '$id'"
if answer=$("$tools/apksigner" verify "$in" 2>&1); then fail "it is signed already"; fi
grep -q "DOES NOT VERIFY" <<<"$answer" || fail "apksigner gave no answer: $answer"
"$tools/zipalign" -c -P 16 4 "$in" >/dev/null || fail "not aligned for phones with 16 KB pages"

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
if [ -z "$key" ]; then
  # A key for these minutes only. It never leaves the folder, and the folder goes when the script ends.
  REHEARSAL_PASSWORD=$(openssl rand -hex 24)
  export REHEARSAL_PASSWORD
  key="$work/throwaway.p12"
  alias=throwaway
  keytool -genkeypair -storetype PKCS12 -keystore "$key" -alias "$alias" -keyalg RSA -keysize 3072 -validity 2 \
    -dname "CN=ClipTiffin rehearsal" -storepass:env REHEARSAL_PASSWORD 2>/dev/null
  pass=(--ks-pass env:REHEARSAL_PASSWORD)
elif [ -n "${RELEASE_KEY_PASSWORD:-}" ]; then
  alias=cliptiffin
  pass=(--ks-pass env:RELEASE_KEY_PASSWORD)
else
  alias=cliptiffin
  pass=()
fi

mkdir -p "$(dirname "$out")"
"$tools/apksigner" sign --ks "$key" --ks-type PKCS12 --ks-key-alias "$alias" "${pass[@]}" \
  --v4-signing-enabled false --out "$out" "$in"

answer=$("$tools/apksigner" verify --print-certs "$out") || fail "the signed app doesn't verify"
certificate=$(sed -n 's/^.*certificate SHA-256 digest: \([0-9a-f]\{64\}\)$/\1/p' <<<"$answer" | sort -u)
[ "$(wc -l <<<"$certificate")" -eq 1 ] && [ -n "$certificate" ] || fail "expected one certificate"
[ "$certificate" != "$preview_certificate" ] || fail "signed with the public preview key"

(cd "$(dirname "$out")" && sha256sum "$(basename "$out")" > SHA256SUMS)
echo "OK: $id $(apk_field "$out" versionName) ($(apk_field "$out" versionCode)), certificate $certificate"
