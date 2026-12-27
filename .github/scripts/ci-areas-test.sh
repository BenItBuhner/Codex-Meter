#!/usr/bin/env bash
# Self-test for ci-areas.sh: each case lists changed files and the areas that must run.
#   .github/scripts/ci-areas-test.sh
set -uo pipefail
cd "$(dirname "$0")"
failed=0
check() { # mode, expected areas (space separated, "all" or "none"), files...
  local mode="$1" want="$2" got
  shift 2
  got="$(printf '%s\n' "$@" | GITHUB_OUTPUT= ./ci-areas.sh "$mode" 2>/dev/null | awk -F= '$2 == "true" { print $1 }' | xargs)"
  case "$want" in
    all) want="$(GITHUB_OUTPUT= ./ci-areas.sh "$mode" --all 2>/dev/null | cut -d= -f1 | xargs)" ;;
    none) want="" ;;
  esac
  if [[ "$got" == "$want" ]]; then
    echo "ok    $mode [$*] -> ${got:-nothing}"
  else
    echo "FAIL  $mode [$*] -> ${got:-nothing}, expected ${want:-nothing}"
    failed=1
  fi
}

check gate "android" android/app/src/main/java/dev/bennett/codexmeter/MainActivity.java
check gate "android" CHANGELOG.md android/ci/shrunk-smoke.sh
check gate "apple" ios/CodexMeter/ContentView.swift macos/ci/perf-budgets.sh
check gate "apple" .swiftlint.yml
check gate "windows" windows/src/CodexMeter.App/MainWindow.cs
check gate "linux" linux/src/CodexMeter.Linux/App.cs
check gate "windows linux" windows/src/CodexMeter.Core/Providers/Cursor.cs
check gate "windows linux" windows/src/CodexMeter.App/Assets/ProviderIcons.g.cs
check gate "apple windows linux" ios/CodexMeterCore/Tests/CodexMeterCoreTests/Fixtures/usage.json
check gate "android windows" android/app/build.gradle.kts windows/README.md windows/installer/setup.iss
check gate "none" README.md docs/ci.md LICENSE
check gate "none" CHANGELOG.md
check gate "none" android/README.md windows/README.md ios/README.md
check gate "none" .github/workflows/ios-ci.yml .github/scripts/wait-for-gate-macos.sh .github/scripts/release-tested.sh
check gate "none" .github/scripts/cancel-merged-pr-macos-runs.sh .github/scripts/preempt-optional-macos.sh
check gate "all" .github/workflows/ci.yml
check gate "all" android/tests/fixtures/codex-usage.json
check gate "all" release-invariants.sh
check gate "all" somewhere/new.txt
check gate "all" .github/CODEOWNERS
check gate "all" .github/scripts/ci-reuse.sh
check gate "all"

check ios "watch" ios/CodexMeterWatch/WatchApp.swift
check ios "watch" ios/ci/check-watch-e2e.sh ios/ci/ocr.swift
check ios "app" ios/CodexMeterTests/AuthenticationTests.swift
check ios "app gallery ipad" ios/CodexMeter/Views/Dashboard.swift ios/CodexMeterUITests/IPadLayoutTests.swift
check ios "ipad" ios/ci/record-ipad-gallery.sh
check ios "gallery" ios/ci/record-demo-gallery.sh
check ios "core" android/tests/fixtures/status/openai.json
check ios "none" ios/README.md android/app/src/main/AndroidManifest.xml
check ios "all" ios/CodexMeterCore/Sources/CodexMeterCore/Usage.swift
check ios "all" ios/CodexMeter.xcodeproj/project.pbxproj
check ios "all" ios/CodexMeterWatchShared/Shared.swift
check ios "all" .github/workflows/ios-ci.yml
check ios "all"

# --keys: an area's key changes exactly when a file its checks read changes.
keys_in() { (cd "$1" && GITHUB_OUTPUT= "$OLDPWD/ci-areas.sh" gate --keys); }
key_check() { # description, areas whose key must change (space separated), command run in the repo
  local what="$1" want="$2" before after changed=""
  shift 2
  before="$(keys_in "$repo")"
  (cd "$repo" && eval "$*" && git add -A >/dev/null)
  after="$(keys_in "$repo")"
  for area in android apple windows linux; do
    [[ "$(grep "^key_$area=" <<< "$before")" != "$(grep "^key_$area=" <<< "$after")" ]] && changed+="$area "
  done
  changed="${changed% }"
  if [[ "$changed" == "$want" ]]; then
    echo "ok    keys: $what -> ${changed:-nothing}"
  else
    echo "FAIL  keys: $what -> ${changed:-nothing}, expected ${want:-nothing}"
    failed=1
  fi
}
repo="$(mktemp -d)"
trap 'rm -rf "$repo"' EXIT
(cd "$repo" && git init -q && mkdir -p android ios windows/src/CodexMeter.Core linux docs .github/workflows \
  && touch android/a ios/b windows/c windows/src/CodexMeter.Core/d linux/e README.md docs/f .github/workflows/ci.yml \
  && git add -A)
key_check "Android file edited" "android" 'echo 1 > android/a'
key_check "iOS file added" "apple" 'echo 1 > ios/new.swift'
key_check "desktop core edited" "windows linux" 'echo 1 > windows/src/CodexMeter.Core/d'
key_check "docs edited" "" 'echo 1 > README.md; echo 1 > docs/f'
key_check "Android file made executable" "android" 'chmod +x android/a'
key_check "gate workflow edited" "android apple windows linux" 'echo 1 > .github/workflows/ci.yml'
key_check "unknown file added" "android apple windows linux" 'echo 1 > top.txt'
key_check "Linux file removed" "linux" 'git rm -qf linux/e'
# A release bump changes only the version, so every key stays (release-invariants.sh checks it).
(cd "$repo" && mkdir -p android/app && printf 'versionName = "2.9.0-alpha.1"\nimplementation("x:y:2.9.0")\n' > android/app/build.gradle.kts \
  && printf '<Version>2.9.0-alpha.1</Version>\n' > windows/Directory.Build.props && touch CHANGELOG.md && git add -A)
bump='sed -i "s/2\.9\.0-alpha\.1/2.9.0-alpha.2/" android/app/build.gradle.kts windows/Directory.Build.props'
key_check "version bumped everywhere, changelog written" "" "$bump; echo notes >> CHANGELOG.md"
key_check "version bumped back in one file only" "windows" 'sed -i "s/2\.9\.0-alpha\.2/2.9.0-alpha.1/" windows/Directory.Build.props'
key_check "dependency version in a version file edited" "android" 'sed -i "s/x:y:2\.9\.0/x:y:2.9.1/" android/app/build.gradle.kts'

exit "$failed"
