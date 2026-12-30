#!/usr/bin/env bash
# Builds the apps of the rehearsal into build/rehearsal, for GitHub's emulators: the preview app of the main branch
# before this commit, the preview app of this commit, and the release app of this commit, unsigned.
set -euo pipefail
cd "$(dirname "$0")/.."

to="$PWD/build/rehearsal"
rm -rf "$to"
mkdir -p "$to"

old=$(git rev-parse origin/main)
[ "$old" != "$(git rev-parse HEAD)" ] || old=$(git rev-parse HEAD^1)
folder="${RUNNER_TEMP:?}/old"
git worktree add --detach "$folder" "$old"
(cd "$folder" && ./gradlew :app:assemblePreview -PsmokeAbi=x86_64)
cp "$folder/app/build/outputs/apk/preview/app-preview.apk" "$to/old.apk"
# Whether the old app keeps the names that Android stores when an app is left (scripts/upgrade_test.py).
if grep -q 'keepnames enum' "$folder/app/proguard-rules.pro"; then touch "$to/old-keeps-names"; fi

./gradlew :app:assemblePreview :app:assembleRelease -PsmokeAbi=x86_64
cp app/build/outputs/apk/preview/app-preview.apk "$to/new.apk"
cp app/build/outputs/apk/release/app-release-unsigned.apk "$to/release-unsigned.apk"
