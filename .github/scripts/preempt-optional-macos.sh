#!/usr/bin/env bash
# Takes macOS runners back for a required CI run. The account gets five macOS runners at once and
# a gate run uses all five. Optional iOS CI and macOS CI runs wait for gates before they start
# (wait-for-gate-macos.sh), but a gate that arrives while they already run would queue behind
# them for 10-20 minutes: #318's gate waited 18-21 minutes that way on alpha.40.
#
# While one of this run's macOS jobs has been queued for over a minute, this cancels one optional
# pull request iOS CI or macOS CI run that holds a macOS runner (the one that started last, so the
# least work is lost), then re-runs it. The re-run waits for the gates again and finishes later,
# so its checks still run. Stops once this run's macOS jobs all have runners, or after 25 minutes.
#
# Needs GH_TOKEN (actions: write), GITHUB_REPOSITORY and RUN_ID.
set -uo pipefail
: "${GITHUB_REPOSITORY:?}" "${RUN_ID:?}"
R="$GITHUB_REPOSITORY"
SECONDS=0
note() { echo "$1"; echo "- $1" >> "${GITHUB_STEP_SUMMARY:-/dev/null}"; }

while (( SECONDS < 1500 )); do
  # This run's macOS jobs that have waited over a minute for a runner, and those not started.
  read -r stuck queued <<< "$(gh api "repos/$R/actions/runs/$RUN_ID/jobs?per_page=100" -q '
    [.jobs[] | select((.labels | any(startswith("macos"))) and (.status == "queued" or .status == "waiting" or .status == "pending"))]
    | "\([.[] | select((now - (.created_at | fromdateiso8601)) > 60)] | length) \(length)"' 2>/dev/null)"
  if [[ "${queued:-x}" == 0 ]]; then
    echo "Every macOS job of this run has a runner (or is done) after ${SECONDS}s"
    exit 0
  fi
  if [[ "${stuck:-0}" == 0 ]]; then sleep 20; continue; fi
  # Optional pull request runs holding macOS runners: "<latest macOS job start> <run id> <workflow>".
  victim="$(for wf in ios-ci.yml macos-ci.yml; do
      gh api "repos/$R/actions/workflows/$wf/runs?event=pull_request&status=in_progress&per_page=20" \
        -q '.workflow_runs[].id' 2>/dev/null | while read -r run; do
          started="$(gh api "repos/$R/actions/runs/$run/jobs?per_page=100" -q '
            [.jobs[] | select((.labels | any(startswith("macos"))) and .status == "in_progress") | .started_at] | max // empty' 2>/dev/null)"
          [[ -n "$started" ]] && echo "$started $run $wf"
        done
    done | sort -r | head -1)"
  if [[ -z "$victim" ]]; then
    echo "$stuck macOS job(s) waiting, but no optional pull request run holds a macOS runner"
    sleep 30
    continue
  fi
  read -r _ run wf <<< "$victim"
  note "Cancelled optional $wf run https://github.com/$R/actions/runs/$run so this required run's macOS jobs could start; it re-runs after the gates."
  gh api -X POST "repos/$R/actions/runs/$run/cancel" >/dev/null 2>&1 || echo "  (could not cancel $run)"
  for _ in $(seq 1 24); do
    [[ "$(gh api "repos/$R/actions/runs/$run" -q .status 2>/dev/null)" == completed ]] && break
    sleep 5
  done
  if ! gh api -X POST "repos/$R/actions/runs/$run/rerun" >/dev/null 2>&1; then
    note "Could not re-run https://github.com/$R/actions/runs/$run; re-run it from its pull request when you need it."
  fi
  sleep 45
done
echo "::notice::Stopped after 25 minutes"
