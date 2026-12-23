#!/usr/bin/env bash
# SpeakMate AI — Fail-Closed Signed Production Release Builder
#
# Uses the existing Gradle `signingConfigs.release` in app/build.gradle.kts:
#   - KEYSTORE_PATH (defaults to ./my-upload-key.jks)
#   - STORE_PASSWORD (required env var, never logged)
#   - KEY_PASSWORD   (required env var, never logged)
#   - keyAlias       ("upload", defined in app/build.gradle.kts)
#
# Produces & verifies:
#   - src/SpeakMateAI.apk
#   - src/SpeakMateAI-Release-Signed.apk  (byte-for-byte identical)
#   - src/SpeakMateAI-Release-Signed.aab
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

EXPECTED_PKG="com.aistudio.speakmate.kqzmxp"
EXPECTED_VERSION_NAME="10.0"
EXPECTED_VERSION_CODE="10"

KEYSTORE_FILE="${KEYSTORE_PATH:-${ROOT_DIR}/my-upload-key.jks}"

if [[ ! -f "$KEYSTORE_FILE" ]]; then
  echo "ERROR: Release keystore not found at: $KEYSTORE_FILE" >&2
  echo "Provide a valid upload keystore via KEYSTORE_PATH or ${ROOT_DIR}/my-upload-key.jks." >&2
  exit 1
fi

BASENAME="$(basename "$KEYSTORE_FILE")"
if [[ "$BASENAME" == "debug.keystore" ]]; then
  echo "ERROR: Refusing to sign a production release with debug.keystore." >&2
  exit 1
fi

if [[ -z "${STORE_PASSWORD:-}" || -z "${KEY_PASSWORD:-}" ]]; then
  echo "ERROR: STORE_PASSWORD and KEY_PASSWORD environment variables must both be set." >&2
  exit 1
fi

SDK_ROOT="${ANDROID_SDK_ROOT:-/opt/android/sdk}"
BUILD_TOOLS_DIR="$(find "$SDK_ROOT/build-tools" -mindepth 1 -maxdepth 1 -type d 2>/dev/null | sort -V | tail -n 1)"
if [[ -z "$BUILD_TOOLS_DIR" || ! -x "$BUILD_TOOLS_DIR/apksigner" ]]; then
  echo "ERROR: apksigner not found under $SDK_ROOT/build-tools." >&2
  exit 1
fi
APKSIGNER="$BUILD_TOOLS_DIR/apksigner"
AAPT2="$BUILD_TOOLS_DIR/aapt2"

echo "Building signed Release APK and Release AAB (credentials not printed)..."
./gradlew :app:assembleRelease :app:bundleRelease

RELEASE_APK="app/build/outputs/apk/release/app-release.apk"
RELEASE_AAB="app/build/outputs/bundle/release/app-release.aab"

if [[ ! -s "$RELEASE_APK" ]]; then
  echo "ERROR: Expected signed release APK missing or empty: $RELEASE_APK" >&2
  exit 1
fi
if [[ ! -s "$RELEASE_AAB" ]]; then
  echo "ERROR: Expected signed release AAB missing or empty: $RELEASE_AAB" >&2
  exit 1
fi

echo "Verifying Release APK signature..."
CERT_OUT="$("$APKSIGNER" verify --verbose --print-certs "$RELEASE_APK")"
echo "$CERT_OUT" | grep -E 'Verified using|Signer #1 certificate (DN|SHA-256)'
if echo "$CERT_OUT" | grep -qi "CN=Android Debug"; then
  echo "ERROR: APK is signed with the Android Debug certificate, not a release certificate!" >&2
  exit 1
fi

if [[ -x "$AAPT2" ]]; then
  BADGING="$("$AAPT2" dump badging "$RELEASE_APK" | head -n 1)"
  echo "Package info: $BADGING"
  echo "$BADGING" | grep -q "name='${EXPECTED_PKG}'" || { echo "ERROR: Unexpected package name!" >&2; exit 1; }
  echo "$BADGING" | grep -q "versionCode='${EXPECTED_VERSION_CODE}'" || { echo "ERROR: Unexpected versionCode!" >&2; exit 1; }
  echo "$BADGING" | grep -q "versionName='${EXPECTED_VERSION_NAME}'" || { echo "ERROR: Unexpected versionName!" >&2; exit 1; }
fi

mkdir -p src
cp -f "$RELEASE_APK" src/SpeakMateAI.apk
cp -f "$RELEASE_APK" src/SpeakMateAI-Release-Signed.apk
cp -f "$RELEASE_AAB" src/SpeakMateAI-Release-Signed.aab

cmp -s src/SpeakMateAI.apk src/SpeakMateAI-Release-Signed.apk
echo "APK_COPIES_IDENTICAL=YES"
ls -la --time-style=full-iso src/SpeakMateAI.apk src/SpeakMateAI-Release-Signed.apk src/SpeakMateAI-Release-Signed.aab
sha256sum src/SpeakMateAI.apk src/SpeakMateAI-Release-Signed.apk src/SpeakMateAI-Release-Signed.aab
