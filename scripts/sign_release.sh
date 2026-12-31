#!/usr/bin/env bash
# The last job of release.yml and the only one that has the owner's key. It runs after the owner's
# approval, and what it makes is public at once.
# Needs GH_TOKEN, GITHUB_SHA, GITHUB_RUN_ID, RELEASE_KEY_BASE64 and RELEASE_KEY_PASSWORD.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
# shellcheck source=scripts/apk_tools.sh
. scripts/apk_tools.sh

version=$(tr -d '[:space:]' < version.txt)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

gh run download "$GITHUB_RUN_ID" -n unsigned -D "$work/unsigned"
unsigned=$(find "$work/unsigned" -name '*.apk')
mapping=$(find "$work/unsigned" -name mapping.txt)
[ -f "$unsigned" ] && [ -f "$mapping" ] || fail "expected one app and its mapping"
scripts/check_release_apk.sh "$unsigned" 36700160
[ "$(apk_field "$unsigned" versionName)" = "$version" ] || fail "the app is not $version"

signed="$work/release/cliptiffin-$version.apk"
base64 -d <<<"$RELEASE_KEY_BASE64" > "$work/release.p12"
unset RELEASE_KEY_BASE64
scripts/rehearse_release.sh "$unsigned" "$signed" --key "$work/release.p12"
rm -f "$work/release.p12"
unset RELEASE_KEY_PASSWORD

expected=$(cat config/release-certificate.txt)
answer=$("$tools/apksigner" verify --print-certs "$signed")
grep -q "certificate SHA-256 digest: $expected\$" <<<"$answer" ||
  fail "signed with another key than config/release-certificate.txt names"

scripts/release_notes.sh > "$work/notes.md"
cp "$mapping" "$work/release/mapping.txt"
# 1.0.0-rc.1 is one to try, 1.0.0 is for everyone.
case "$version" in *-*) kind=(--prerelease) ;; *) kind=(--latest) ;; esac
# Uploads first and publishes last, and that also makes the tag: if anything fails nothing is public.
gh release create "v$version" --target "$GITHUB_SHA" "${kind[@]}" --title "ClipTiffin $version" --notes-file "$work/notes.md" \
  "$signed" "$work/release/SHA256SUMS" "$work/release/mapping.txt" ||
  fail "not published. If it says the tag may not be made: release plan section 7, step 6"
