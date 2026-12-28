# shellcheck shell=bash
# Sourced by the other scripts. Finds the Android build tools and reads facts from an APK.
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
tools="$sdk/build-tools/37.0.0"
[ -x "$tools/aapt2" ] && [ -x "$tools/apksigner" ] || {
  echo "Set ANDROID_HOME and install build-tools;37.0.0" >&2
  exit 1
}

fail() {
  echo "FAIL: $*" >&2
  exit 1
}

# apk_field <apk> <name|versionCode|versionName>
apk_field() {
  "$tools/aapt2" dump badging "$1" | sed -n "s/^package:.* $2='\([^']*\)'.*/\1/p"
}

apk_abis() {
  unzip -Z1 "$1" 'lib/*' 2>/dev/null | cut -d/ -f2 | sort -u | paste -sd' ' -
}

# The SHA-256 of the certificate in config/preview.p12.
# shellcheck disable=SC2034
preview_certificate="fbedc6c5600715d0e99ec031564abdadb18cc628494997fc1f5e033add8dbf21"
