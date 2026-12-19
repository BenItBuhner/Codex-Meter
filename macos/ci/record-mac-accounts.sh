#!/usr/bin/env bash
# Records the Mac accounts walk-through (CodexMeterMacUITests/MacAccountsWalkthroughTests):
# the screen is recorded with screencapture while the UI test drives the app, and the test's
# stills are collected from /tmp/codex-meter-mac-gallery.
set -euo pipefail

OUT_DIR="${1:?output directory required}"
DERIVED_DATA="${2:-DerivedData}"
shift 2 || true
SIGNING_ARGS=("$@")

STAGING_DIR="/tmp/codex-meter-mac-gallery"
rm -rf "$STAGING_DIR"
mkdir -p "$STAGING_DIR" "$OUT_DIR"

STATUS=0
for appearance in light dark; do
  test="testLight"; [[ "$appearance" == dark ]] && test="testDark"
  video="$OUT_DIR/mac-$appearance-${WALK_NAME:-accounts}.mov"
  # -V caps the recording; it is stopped as soon as the test ends.
  screencapture -v -C -k -V 240 "$video" >/dev/null 2>&1 &
  REC=$!
  set +e
  xcodebuild test-without-building \
    -project CodexMeterMac.xcodeproj -scheme CodexMeterMac \
    -destination 'platform=macOS' \
    -derivedDataPath "$DERIVED_DATA" \
    -resultBundlePath "${WALK_RESULTS:-MacAccounts}-$appearance.xcresult" \
    -only-testing:"CodexMeterMacUITests/${WALK_TEST:-MacAccountsWalkthroughTests}/$test" \
    "${SIGNING_ARGS[@]}"
  result=$?
  set -e
  [[ $result -ne 0 ]] && STATUS=$result
  kill -INT "$REC" 2>/dev/null || true
  wait "$REC" 2>/dev/null || true
  if [[ -s "$video" ]] && command -v ffmpeg >/dev/null; then
    ffmpeg -loglevel error -y -i "$video" -vf scale=1600:-2 -c:v libx264 -pix_fmt yuv420p "${video%.mov}.mp4" && rm -f "$video"
  fi
done

cp -f "$STAGING_DIR"/*.png "$OUT_DIR" 2>/dev/null || true
if ! compgen -G "$OUT_DIR/*.png" >/dev/null; then
  # The UI test runner may not reach /tmp: take the stills from the result bundles instead.
  for appearance in light dark; do
    xcrun xcresulttool export attachments --path "${WALK_RESULTS:-MacAccounts}-$appearance.xcresult" --output-path "$OUT_DIR/attachments-$appearance" || true
  done
fi
ls -la "$OUT_DIR"
exit "$STATUS"
