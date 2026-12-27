#!/usr/bin/env bash
# Works out which parts of CI a change needs, from the files it changes, so a pull request that only
# touches one app doesn't wait on the others.
#
#   .github/scripts/ci-areas.sh gate < changed-files   android, apple, windows, linux (CI gate jobs)
#   .github/scripts/ci-areas.sh ios  < changed-files   core, app, gallery, ipad, watch (iOS CI jobs)
#   .github/scripts/ci-areas.sh <gate|ios> --all       every area (pushes, manual runs, "full CI")
#   .github/scripts/ci-areas.sh <gate|ios> --keys      a content key per area, for the checkout
#
# Prints `area=true|false` lines (or `key_area=<hash>` with --keys), and appends them to
# $GITHUB_OUTPUT when it is set. It fails open: an empty list, a shared file or any path it doesn't
# know turns every area on. Only a list it fully understands turns anything off.
#
# --keys hashes every tracked file an area's checks can read, by the same rules: a file the rules
# don't know, or a shared one, goes into every area's key. Two checkouts with the same key give
# that area's checks the same inputs, so CI can reuse a pass instead of running them again
# (.github/scripts/ci-reuse.sh). Self-test: .github/scripts/ci-areas-test.sh.
#
# The app version is left out of the keys: in the files that write it down (VERSION_FILES, the
# same ones release-invariants.sh checks), the current versionName is hashed as a placeholder. So
# a release bump that only changes the version (and CHANGELOG.md, which no gate job reads) keeps
# every key and reuses the pass of the code it ships. release-invariants.sh runs on every gate run
# to check that the version agrees everywhere and has changelog notes. A file that still has
# another version, or any other edit, changes its key as usual.
set -uo pipefail

MODE="${1:?gate or ios}"
case "$MODE" in
  gate) AREAS=(android apple windows linux) ;;
  ios) AREAS=(core app gallery ipad watch) ;;
  *) echo "usage: $0 gate|ios [--all|--keys] < changed-files" >&2; exit 2 ;;
esac

# Sets R to the areas a file feeds ("" for none, ALL for every area) and WHY when it is ALL.
classify_gate() {
  WHY=""
  case "$1" in
    # The gate's own definition, and files every stack's checks read.
    .github/workflows/ci.yml|.github/scripts/ci-areas*.sh|.github/scripts/ci-reuse.sh) R=ALL WHY="CI definition $1" ;;
    release-invariants.sh|header-case.sh|run-tests.sh|lint.sh|build.sh|.editorconfig) R=ALL WHY="shared file $1" ;;
    android/tests/fixtures/*) R=ALL WHY="shared fixture $1" ;;
    # Other workflows and their data, and the scripts only they use, run outside the gate.
    .github/workflows/*|.github/app-session-shots/*|.github/open-routing/*|.github/update-proof/*) R="" ;;
    .github/scripts/wait-for-gate-macos.sh|.github/scripts/release-tested.sh|.github/dependabot.yml) R="" ;;
    .github/scripts/cancel-merged-pr-macos-runs.sh|.github/scripts/preempt-optional-macos.sh) R="" ;;
    .github/scripts/payload.sh) R=android ;;
    .github/*) R=ALL WHY="unclassified workflow file $1" ;;
    .swiftlint.yml) R=apple ;;
    # The iOS core fixtures are read by the desktop core tests too.
    ios/CodexMeterCore/Tests/CodexMeterCoreTests/Fixtures/*) R="apple windows linux" ;;
    # The desktop core and the provider icons are shared by the Windows and Linux apps.
    windows/src/CodexMeter.Core/*|windows/tests/CodexMeter.Core.Tests/*|windows/src/CodexMeter.App/Assets/ProviderIcons.g.cs)
      R="windows linux" ;;
    # No build or test reads Markdown. release-invariants.sh checks CHANGELOG.md has notes for the
    # version, and the gate's "Changed areas" job runs it on every run.
    *.md|LICENSE|.gitignore|.gitattributes|docs/*) R="" ;;
    android/*) R=android ;;
    windows/*) R=windows ;;
    linux/*) R=linux ;;
    ios/*|macos/*) R=apple ;;
    *) R=ALL WHY="unclassified path $1" ;;
  esac
}

classify_ios() {
  WHY=""
  case "$1" in
    .github/workflows/ios-ci.yml|.github/scripts/ci-areas*.sh) R=ALL WHY="iOS CI definition $1" ;;
    *.md|ios/LICENSE) R="" ;;
    ios/CodexMeterWatch/*|ios/CodexMeterWatchWidgets/*|ios/ci/record-watch-gallery.sh|ios/ci/check-watch-e2e.sh|ios/ci/ocr.swift) R=watch ;;
    ios/ci/record-demo-gallery.sh) R=gallery ;;
    ios/ci/record-ipad-gallery.sh) R=ipad ;;
    ios/CodexMeterTests/*) R=app ;;
    # The app, its widgets and its UI tests: every job that runs the iPhone or iPad app.
    ios/CodexMeter/*|ios/CodexMeterWidgets/*|ios/CodexMeterUITests/*) R="app gallery ipad" ;;
    # The core package reads the shared provider fixtures.
    android/tests/fixtures/*) R=core ;;
    # The core package, the shared watch code and the project itself feed everything.
    ios/*) R=ALL WHY="shared iOS path $1" ;;
    # Everything outside ios/ is checked by the gate and the other workflows.
    *) R="" ;;
  esac
}

out() {
  printf '%s' "$1"
  [[ -n "${GITHUB_OUTPUT:-}" ]] && printf '%s' "$1" >> "$GITHUB_OUTPUT"
  exit 0
}

# Where the app version is written down; keep in step with release-invariants.sh.
VERSION_FILES=(
  android/app/build.gradle.kts android/wear/build.gradle.kts android/build.sh
  android/app/src/main/java/dev/bennett/codexmeter/AppConstants.java
  ios/CodexMeter.xcodeproj/project.pbxproj macos/CodexMeterMac.xcodeproj/project.pbxproj
  windows/Directory.Build.props linux/Directory.Build.props
)

if [[ "${2:-}" == --keys ]]; then
  # The version this checkout ships (from the staged android/app/build.gradle.kts).
  version="$(git show :android/app/build.gradle.kts 2>/dev/null | awk -F'"' '/versionName = "/ { print $2; exit }')"
  [[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[A-Za-z]+\.[0-9]+)?$ ]] || version=""
  declare -A versioned
  for f in "${VERSION_FILES[@]}"; do versioned[$f]=1; done
  # One line per tracked file (mode, blob hash, path) into each key the file feeds.
  declare -A lines
  for area in "${AREAS[@]}"; do lines[$area]=""; done
  index="$(git ls-files -s)" || { echo "git ls-files failed" >&2; exit 1; }
  while IFS= read -r line; do
    path="${line#*$'\t'}"
    if [[ -n "$version" && -n "${versioned[$path]:-}" ]]; then
      # Same mode and path; the hash is of the staged file with the version as a placeholder.
      blob="$(git show ":$path" | sed "s/${version//./\\.}/@VERSION@/g" | git hash-object --stdin)" || blob=unreadable
      line="${line%% *} $blob 0"$'\t'"$path"
    fi
    "classify_$MODE" "$path"
    if [[ "$R" == ALL ]]; then
      for area in "${AREAS[@]}"; do lines[$area]+="$line"$'\n'; done
    else
      for area in $R; do lines[$area]+="$line"$'\n'; done
    fi
  done <<< "$index"
  text=""
  for area in "${AREAS[@]}"; do
    text+="key_$area=$(printf '%s' "${lines[$area]}" | sha256sum | cut -c1-40)"$'\n'
  done
  out "$text"
fi

declare -A on
for area in "${AREAS[@]}"; do on[$area]=false; done
reason=""

emit() {
  local area text=""
  [[ -n "$reason" ]] && echo "Running every area: $reason" >&2
  for area in "${AREAS[@]}"; do text+="$area=${on[$area]}"$'\n'; done
  out "$text"
}
everything() {
  local area
  reason="$1"
  for area in "${AREAS[@]}"; do on[$area]=true; done
  emit
}

[[ "${2:-}" == --all ]] && everything "full run requested"

files="$(cat)"
[[ -n "${files//[[:space:]]/}" ]] || everything "no changed files listed"

while IFS= read -r f; do
  [[ -n "$f" ]] || continue
  "classify_$MODE" "$f"
  [[ "$R" == ALL ]] && everything "$WHY"
  for area in $R; do on[$area]=true; done
done <<< "$files"
emit
