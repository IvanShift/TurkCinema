#!/usr/bin/env bash
# Hosted runners can include the SDK without putting sdkmanager on PATH.
set -euo pipefail

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
tools="$sdk/build-tools/35.0.0"

has_sdk() {
  [[ -f "$sdk/platforms/android-35/android.jar" && -x "$tools/aapt" &&
     -x "$tools/apksigner" && -x "$tools/zipalign" ]]
}

if ! has_sdk; then
  manager="$sdk/cmdline-tools/latest/bin/sdkmanager"
  if [[ ! -x "$manager" ]]; then
    echo "::error::Android API 35 or Build Tools 35.0.0 missing under $sdk, and no manager at $manager"
    exit 1
  fi
  "$manager" --sdk_root="$sdk" 'platforms;android-35' 'build-tools;35.0.0'
  has_sdk || { echo "::error::Android SDK installation incomplete at $sdk"; exit 1; }
fi

echo "ANDROID_HOME=$sdk" >> "$GITHUB_ENV"
echo "Using API 35 and Build Tools 35.0.0 from $sdk"
