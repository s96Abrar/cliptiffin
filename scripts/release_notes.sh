#!/usr/bin/env bash
# Prints the part of the changelog that belongs to the version in version.txt.
set -euo pipefail
cd "$(dirname "$0")/.."
awk -v heading="## $(tr -d '[:space:]' < version.txt)" '$0 == heading { on = 1; next } /^## / { on = 0 } on' docs/release/CHANGELOG.md
