#!/usr/bin/env bash
# Makes the small media files of the emulator tests from ffmpeg's own test picture and a tone. Needs ffmpeg with libx264
# on the computer; the app never uses it. The files are in the repository, so run this only to change them.
#   sample-video.mp4   picture only, and
#   sample-audio.m4a   sound only: in pieces, as YouTube sends them
#   sample-whole.mp4   both in one file, with the index first, as Facebook sends it
#   sample-long.mp4    30 seconds, upright, for the player
set -euo pipefail
out="$(cd "$(dirname "$0")/.." && pwd)/app/src/androidTest/assets"
mkdir -p "$out"

picture=(-f lavfi -i "testsrc=size=320x180:rate=25:duration=4")
sound=(-f lavfi -i "sine=frequency=440:sample_rate=44100:duration=4")
x264=(-c:v libx264 -preset veryslow -crf 35 -pix_fmt yuv420p -profile:v main -g 50)
aac=(-c:a aac -b:a 32k -ac 1)
plain=(-map_metadata -1 -fflags +bitexact -flags:v +bitexact -flags:a +bitexact)
pieces=(-movflags +dash+frag_keyframe+empty_moov+default_base_moof -frag_duration 2000000)
run() { ffmpeg -hide_banner -loglevel error -y "$@"; }

run "${picture[@]}" "${x264[@]}" "${plain[@]}" "${pieces[@]}" "$out/sample-video.mp4"
run "${sound[@]}" "${aac[@]}" "${plain[@]}" "${pieces[@]}" -f mp4 "$out/sample-audio.m4a"
run "${picture[@]}" "${sound[@]}" "${x264[@]}" "${aac[@]}" "${plain[@]}" -movflags +faststart "$out/sample-whole.mp4"
run -f lavfi -i "testsrc=size=180x320:rate=10:duration=30" -f lavfi -i "sine=frequency=440:sample_rate=44100:duration=30" \
  "${x264[@]}" -g 10 "${aac[@]}" -b:a 16k "${plain[@]}" -movflags +faststart "$out/sample-long.mp4"
ls -l "$out"
