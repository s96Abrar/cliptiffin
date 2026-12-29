#!/usr/bin/env bash
# Prints the summary of a preview build as Markdown.
# Usage: VERSION= NAME= REF= SHA= NOTE= preview_summary.sh <folder>
set -euo pipefail

folder="$1"

# One line without backticks or control characters, so the text can't leave its code block.
plain() {
  printf '%s' "$1" | tr '\r\n\t' '   ' | tr -d '\000-\037\177`' | cut -c1-200 | iconv -c -f UTF-8 -t UTF-8
}

echo "## ClipTiffin Preview $VERSION"
echo
echo '```text'
echo "Branch: $(plain "$REF")"
echo "Commit: $SHA"
echo "SHA-256: $(cut -d' ' -f1 "$folder/SHA256SUMS.txt")"
note=$(plain "${NOTE:-}")
if [ -n "$note" ]; then echo "Note: $note"; fi
echo '```'
echo
if [ "$REF" != "main" ]; then
  echo "**Not from main.** A later build from main can have a lower version number. If Android then says \"App not installed\", uninstall ClipTiffin Preview first. That deletes what is saved in it."
  echo
fi
cat <<TXT
### Install it
1. Scroll down to **Artifacts** and download **$NAME**. You must be signed in to GitHub. It is a zip, kept for 30 days.
2. On a 64-bit phone with Android 10 or later, open the zip in the Files app, extract it, and tap the APK.
3. Allow the installation if Android asks. The app appears as **ClipTiffin Preview**.

More help: sections 4 and 5 of docs/release/release-plan.md.
TXT
