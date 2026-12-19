#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
VERSION_NAME="2.9.0-alpha.56"
DIST="$ROOT/dist"
SIGNING_DIR="$ROOT/.local-signing"
KEYSTORE="$SIGNING_DIR/codex-meter-local.p12"
PASS_FILE="$SIGNING_DIR/password"

if [[ -z "${JAVA_HOME:-}" && -d "/Applications/Android Studio.app/Contents/jbr/Contents/Home" ]]; then
  export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
fi
if [[ -z "${ANDROID_SDK_ROOT:-}" && -d "$HOME/Library/Android/sdk" ]]; then
  export ANDROID_SDK_ROOT="$HOME/Library/Android/sdk"
fi

mkdir -p "$DIST" "$SIGNING_DIR"
if [[ ! -f "$KEYSTORE" ]]; then
  openssl rand -hex 24 > "$PASS_FILE"
  chmod 600 "$PASS_FILE"
  STORE_PASS="$(<"$PASS_FILE")"
  "$JAVA_HOME/bin/keytool" -genkeypair \
    -storetype PKCS12 \
    -keystore "$KEYSTORE" -storepass "$STORE_PASS" -keypass "$STORE_PASS" \
    -alias codexmeter -keyalg RSA -keysize 3072 -validity 10000 \
    -dname "CN=Codex Meter Local Build, OU=Personal Android App, O=Local Build" \
    >/dev/null 2>&1
fi

# The phone and watch apps build side by side. BUILD_EXTRA_ARGS adds Gradle flags (release tags whose
# commit already passed lint on its push skip the lint-vital pass, see build-apk.yml).
# shellcheck disable=SC2086
"$ROOT/gradlew" --project-dir "$ROOT" \
  :app:assembleRelease \
  :wear:assembleRelease \
  --parallel \
  --console=plain ${BUILD_EXTRA_ARGS:-}

SOURCE_APK="$ROOT/app/build/outputs/apk/release/app-release.apk"
OUT="$DIST/CodexMeter-$VERSION_NAME.apk"
cp "$SOURCE_APK" "$OUT"

WEAR_SOURCE_APK="$ROOT/wear/build/outputs/apk/release/wear-release.apk"
WEAR_OUT="$DIST/CodexMeter-Wear-$VERSION_NAME.apk"
cp "$WEAR_SOURCE_APK" "$WEAR_OUT"
# R8's maps from shrunk names back to the libraries' own, for reading a crash report. The app's own
# classes keep their names (app/proguard-rules.pro), so most traces read without them.
cp "$ROOT/app/build/outputs/mapping/release/mapping.txt" "$DIST/CodexMeter-$VERSION_NAME-mapping.txt"
cp "$ROOT/wear/build/outputs/mapping/release/mapping.txt" "$DIST/CodexMeter-Wear-$VERSION_NAME-mapping.txt"

APKSIGNER="$(find "$ANDROID_SDK_ROOT/build-tools" -type f -name apksigner | sort | tail -1)"
"$APKSIGNER" verify --verbose --print-certs "$OUT"
"$APKSIGNER" verify --verbose --print-certs "$WEAR_OUT"
(cd "$DIST" && sha256sum "$(basename "$OUT")" "$(basename "$WEAR_OUT")") | tee "$DIST/SHA256SUMS.txt"
echo "Built $OUT"
echo "Built $WEAR_OUT"
