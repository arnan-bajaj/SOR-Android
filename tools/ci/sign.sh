#!/bin/bash
# Signs an APK with the release key. With no APK, only checks that the key works and is the right one.
#   ANDROID_KEYSTORE=<sor-release.jks in base64> ANDROID_KEY_PROPERTIES=<text of keystore.properties> tools/ci/sign.sh [in.apk out.apk]
set -euo pipefail
# The certificate every released APK has (README, "Signing"). Any other key can't update the app on people's phones.
CERT="${CERT:-faf10699cbf878b00914ecea4a439127269a4b12d0faee0b4ecb657e4b000aa0}"
stop() { echo "::error::$1"; exit 1; }
[ -n "${ANDROID_KEYSTORE:-}" ] && [ -n "${ANDROID_KEY_PROPERTIES:-}" ] || stop "Add ANDROID_KEYSTORE and ANDROID_KEY_PROPERTIES to the release environment (README, Release from GitHub)."
prop() { tr -d '\r' <<< "$ANDROID_KEY_PROPERTIES" | sed -n "s/^ *$1 *[=:] *//p" | head -1; }
export STORE_PASS KEY_PASS
STORE_PASS="$(prop storePassword)"; KEY_PASS="$(prop keyPassword)"; ALIAS="$(prop keyAlias)"
[ -n "$STORE_PASS" ] && [ -n "$KEY_PASS" ] && [ -n "$ALIAS" ] || stop "ANDROID_KEY_PROPERTIES should be all the text in keystore.properties: storePassword, keyAlias and keyPassword, one per line."
# GitHub hides the secret as a whole; this hides the passwords in it too
echo "::add-mask::$STORE_PASS"; echo "::add-mask::$KEY_PASS"
DIR="$(mktemp -d)"; trap 'rm -rf "$DIR"' EXIT
(umask 077; tr -d ' \r\n' <<< "$ANDROID_KEYSTORE" | base64 -d > "$DIR/key.jks" 2>/dev/null) || stop "ANDROID_KEYSTORE isn't the key file in base64. Copy it again."
GOT="$(keytool -exportcert -keystore "$DIR/key.jks" -storepass:env STORE_PASS -alias "$ALIAS" 2>/dev/null | sha256sum | cut -d' ' -f1)" || stop "The key file doesn't open. ANDROID_KEYSTORE is incomplete, or the password or keyAlias in ANDROID_KEY_PROPERTIES is wrong."
[ "$GOT" = "$CERT" ] || stop "This isn't the key the released app is signed with, so phones would refuse the update. Use ~/.sor-android/sor-release.jks."
keytool -certreq -keystore "$DIR/key.jks" -storepass:env STORE_PASS -keypass:env KEY_PASS -alias "$ALIAS" >/dev/null 2>&1 || stop "The keyPassword in ANDROID_KEY_PROPERTIES is wrong."
echo "The release key works."
[ $# = 2 ] || exit 0
TOOLS="${ANDROID_HOME:?}/build-tools/37.0.0"
"$TOOLS/apksigner" sign --ks "$DIR/key.jks" --ks-pass env:STORE_PASS --key-pass env:KEY_PASS --ks-key-alias "$ALIAS" --v4-signing-enabled false --out "$2" "$1"
"$TOOLS/apksigner" verify --print-certs "$2" | grep -q "SHA-256 digest: $CERT" || stop "The signed APK doesn't carry the release certificate."
"$TOOLS/zipalign" -c -P 16 4 "$2" || stop "The signed APK isn't aligned."
"$TOOLS/aapt" dump badging "$2" | head -1 | cut -d' ' -f1-4
