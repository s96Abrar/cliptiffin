#!/usr/bin/env bash
# Checks the preview APK and puts it in a folder with its SHA-256 and short instructions.
# Usage: pack_preview.sh <apk> <output-folder>
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
# shellcheck source=scripts/apk_tools.sh
. "$here/apk_tools.sh"

apk="$1"
out="$2"
[ -f "$apk" ] || fail "no file $apk"

id=$(apk_field "$apk" name)
[ "$id" = "app.cliptiffin.preview" ] || fail "application id is '$id'"

abis=$(apk_abis "$apk")
[ "$abis" = "arm64-v8a" ] || fail "ABIs are '$abis', expected only arm64-v8a"

code=$(apk_field "$apk" versionCode)
commits=$(git rev-list --count HEAD)
[ "$code" = "$commits" ] || fail "version code is $code, but there are $commits commits"

"$tools/apksigner" verify "$apk" || fail "the signature is not valid"
digests=$("$tools/apksigner" verify --print-certs "$apk" | sed -n 's/^.*certificate SHA-256 digest: //p' | sort -u)
[ "$digests" = "$preview_certificate" ] || fail "signed with another key: $digests"

version=$(apk_field "$apk" versionName)
name="cliptiffin-preview-$version-$code"
[[ "$name" =~ ^[a-z0-9.-]+$ ]] || fail "odd name: $name"
file="cliptiffin-preview-$code.apk"

rm -rf "$out"
mkdir -p "$out"
cp "$apk" "$out/$file"
cp "$here/../LICENSE" "$out/LICENSE.txt"
cp "$here/../docs/legal/licences.md" "$out/LICENCES.md"
(cd "$out" && sha256sum "$file" > SHA256SUMS.txt)
cat > "$out/INSTALL.txt" <<TXT
ClipTiffin Preview $version ($code)

This is a test build. It installs as "ClipTiffin Preview", next to the real app.
You need a 64-bit phone with Android 10 or later.

1. Tap $file in the Files app.
2. If Android asks, allow this source to install apps, and go back.
3. Tap Install. If Play Protect warns, choose "More details", then "Install anyway".

A newer test build installs over an older one and keeps what you saved.
"App not installed" means that a newer one is already on the phone. Uninstall "ClipTiffin Preview"
first. That deletes everything saved in it.

To check the download on a computer: sha256sum -c SHA256SUMS.txt
Take test builds only from this project's Actions page: their signing key is public.

Free software under GPL-3.0 (LICENSE.txt). The parts it contains: LICENCES.md.
The source of exactly this build: https://github.com/s96Abrar/cliptiffin/tree/$(git rev-parse HEAD)
TXT

echo "OK: $id $version ($code), $abis, signed with the preview key"
if [ -n "${GITHUB_OUTPUT:-}" ]; then
  {
    echo "name=$name"
    echo "version=$version ($code)"
  } >> "$GITHUB_OUTPUT"
fi
