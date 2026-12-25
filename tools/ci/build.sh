#!/bin/bash
# Tests the app and builds the release version, without the release key (sign.sh adds it).
#   tools/ci/build.sh <version code>
set -euo pipefail
cd "$(dirname "$0")/../.."
SDK="${ANDROID_HOME:?}"
MGR="$SDK/cmdline-tools/latest/bin/sdkmanager"
[ -d "$SDK/platforms/android-37.2" ] && [ -d "$SDK/build-tools/37.0.0" ] || { (yes || true) | "$MGR" --licenses >/dev/null; "$MGR" "platforms;android-37.2" "build-tools;37.0.0" >/dev/null; }
[ -z "${JAVA_HOME_21_X64:-}" ] || export JAVA_HOME="$JAVA_HOME_21_X64"
./gradlew :app:testDebugUnitTest :app:assembleRelease -PversionCode="$1" --console=plain
