#!/usr/bin/env bash
# Holds an optional macOS workflow (iOS CI, macOS CI) on a cheap Ubuntu runner until no required
# "CI gate" run needs the macOS runners. The account gets five macOS runners at once, and a gate
# run uses all five, so any optional macOS job that starts first makes a gate wait.
#
# Waits while any CI run (this pull request's, another pull request's, or a push to alpha or main)
# is still working out its areas or has macOS jobs that haven't finished, and while a release
# tag's Mac build is running. On alpha.40, #317's galleries started the moment #317's own gate had
# runners, then held them while #318's gate queued for 18-21 minutes; only the pull request's own
# gate counted then. Also waits up to 20 minutes after this pull request's own gate fails. Proceeds
# anyway after 20 minutes. Required gates that still find the runners
# busy take them back with preempt-optional-macos.sh.
#
# Needs GH_TOKEN (actions: read), GITHUB_REPOSITORY and HEAD_SHA.
set -uo pipefail
: "${HEAD_SHA:?}" "${GITHUB_REPOSITORY:?}"
R="$GITHUB_REPOSITORY"
SECONDS=0

# For one run: "<Changed areas status or none> <macOS jobs not finished>".
run_state() {
  gh api "repos/$R/actions/runs/$1/jobs?per_page=100" -q '
    ([.jobs[] | select(.name == "Changed areas")][0].status // "none") + " " +
    ([.jobs[] | select((.labels | any(startswith("macos"))) and .status != "completed")] | length | tostring)' 2>/dev/null
}

while (( SECONDS < 1200 )); do
  busy=""
  own="$(gh api "repos/$R/actions/runs?head_sha=$HEAD_SHA&event=pull_request&per_page=50" \
    -q '[.workflow_runs[] | select(.name == "CI")] | max_by(.run_number) | .id // empty' 2>/dev/null)"
  [[ -n "$own" ]] || busy="no CI run for $HEAD_SHA yet"
  # A gate that just failed is usually re-run or fixed within minutes, and a re-run of a failed
  # job doesn't re-run the gate's runner priority job, so it would queue behind these runs.
  if [[ -n "$own" ]]; then
    failed_ago="$(gh api "repos/$R/actions/runs/$own" -q '
      select(.status == "completed" and .conclusion == "failure") | now - (.updated_at | fromdateiso8601) | floor' 2>/dev/null)"
    [[ "$failed_ago" =~ ^[0-9]+$ ]] && (( failed_ago < 1200 )) && busy="this pull request's CI run $own failed ${failed_ago}s ago and may be re-run"
  fi
  # Every CI run in flight, and release tags' Mac builds (macOS CI on a push).
  runs="$( {
    gh api "repos/$R/actions/workflows/ci.yml/runs?per_page=30" \
      -q '.workflow_runs[] | select(.status != "completed") | .id' 2>/dev/null
    gh api "repos/$R/actions/workflows/macos-ci.yml/runs?event=push&per_page=5" \
      -q '.workflow_runs[] | select(.status != "completed") | .id' 2>/dev/null
  } | sort -u | xargs)"
  for run in $own $runs; do
    read -r changes mac <<< "$(run_state "$run")"
    if [[ ( "$changes" != none && "$changes" != completed ) || "${mac:-0}" != 0 ]]; then
      busy+="${busy:+; }run $run: Changed areas ${changes:-?}, ${mac:-?} macOS job(s) not finished"
    fi
  done
  if [[ -z "$busy" ]]; then
    echo "No required run needs the macOS runners after ${SECONDS}s"
    exit 0
  fi
  echo "Waiting: $busy"
  sleep 30
done
echo "::notice::Stopped waiting for required runs' macOS jobs after 20 minutes"
