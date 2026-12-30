#!/usr/bin/env bash
# CI only: runs beside the emulator. The emulator can leave its crash reporter behind when it closes. That one keeps
# the output open, and the step that started the emulator then waits until the whole job is cut off: no second try
# after a failed start, and no green result after a good run. Seen on API 29.
# Usage: end_leftovers.sh [seconds between two looks]
set -euo pipefail

pause="${1:-5}"
gone=0
while true; do
  sleep "$pause"
  if ! pgrep crashpad_handle >/dev/null || pgrep qemu-system >/dev/null; then
    gone=0
    continue
  fi
  gone=$((gone + 1))
  # Four looks in a row, so that an emulator that is just starting or closing is left alone.
  if [ "$gone" -ge 4 ]; then
    pkill -9 crashpad_handle || true
    gone=0
  fi
done
