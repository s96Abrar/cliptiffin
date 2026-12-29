#!/usr/bin/env bash
# Runs only LiveSpikeTest on a booted emulator (P5.8). Started by .github/workflows/live-spike.yml, by hand.
set -euo pipefail
cd "$(dirname "$0")/.."
rm -rf app/build/outputs/connected_android_test_additional_output
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=app.cliptiffin.LiveSpikeTest \
  -Pandroid.testInstrumentationRunnerArguments.live=true
