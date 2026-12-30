#!/usr/bin/env bash
# The last job of release.yml and the only one that has the owner's key. Makes a draft; the owner publishes it.
# Needs TAG, GH_TOKEN, GITHUB_RUN_ID, RELEASE_KEY_BASE64 and RELEASE_KEY_PASSWORD.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
# shellcheck source=scripts/apk_tools.sh
. scripts/apk_tools.sh

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

gh run download "$GITHUB_RUN_ID" -n unsigned -D "$work/unsigned"
unsigned=$(find "$work/unsigned" -name '*.apk')
mapping=$(find "$work/unsigned" -name mapping.txt)
[ -f "$unsigned" ] && [ -f "$mapping" ] || fail "expected one app and its mapping"
scripts/check_release_apk.sh "$unsigned" 36700160
[ "v$(apk_field "$unsigned" versionName)" = "$TAG" ] || fail "the app is not $TAG"

signed="$work/release/cliptiffin-${TAG#v}.apk"
base64 -d <<<"$RELEASE_KEY_BASE64" > "$work/release.p12"
unset RELEASE_KEY_BASE64
scripts/rehearse_release.sh "$unsigned" "$signed" --key "$work/release.p12"
rm -f "$work/release.p12"
unset RELEASE_KEY_PASSWORD

expected=$(cat config/release-certificate.txt)
answer=$("$tools/apksigner" verify --print-certs "$signed")
grep -q "certificate SHA-256 digest: $expected\$" <<<"$answer" ||
  fail "signed with another key than config/release-certificate.txt names"

# The part of the changelog under this version.
awk -v heading="## ${TAG#v}" '$0 == heading { on = 1; next } /^## / { on = 0 } on' docs/release/CHANGELOG.md > "$work/notes.md"
cp "$mapping" "$work/release/mapping.txt"
gh release create "$TAG" --draft --verify-tag --title "ClipTiffin ${TAG#v}" --notes-file "$work/notes.md" \
  "$signed" "$work/release/SHA256SUMS" "$work/release/mapping.txt"
