#!/usr/bin/env bash
# Finds CI areas whose exact inputs already passed, so the gate doesn't run their checks again.
#
#   .github/scripts/ci-reuse.sh android=<key> apple=<key> ...
#
# Keys come from `ci-areas.sh gate --keys`: a hash of every tracked file an area's checks read.
# When the gate passes, it uploads an empty artifact named ci-passed-<area>-<key> for each area
# it ran. This looks those up and prints `reused_<area>=true|false` (also to $GITHUB_OUTPUT).
#
# A merge into alpha usually has the same inputs as its pull request's last run, and a pull
# request push that only touches one app leaves the other areas' keys as they were, so most of
# those runs reuse the earlier pass. A marker counts only when this repository's own CI workflow
# made it (not a fork's pull request run). Any failed lookup reuses nothing, so the checks run.
#
# Another run may be checking the same inputs right now: on alpha.40 the version bump's pull
# request and the alpha push before it ran the same 15-minute checks side by side, on the same
# five macOS runners. Each run that starts an area's checks uploads ci-running-<area>-<key>. When
# every area this run would check (WANTED_AREAS, default all) is already running elsewhere, this
# waits for those runs (up to WAIT_LIMIT seconds, default 20 minutes) and reuses their passes; an
# area whose other run ends without passing runs here after all.
# Needs GH_TOKEN (actions: read) and GITHUB_REPOSITORY.
set -uo pipefail
: "${GITHUB_REPOSITORY:?}"
WORKFLOW_PATH="${WORKFLOW_PATH:-.github/workflows/ci.yml}"
R="$GITHUB_REPOSITORY"
WAIT_LIMIT="${WAIT_LIMIT:-1200}"

# Prints the id of the newest unexpired artifact run of that name from this repository's own
# branches, filtered by jq condition $2 on the run (default: any).
marker_run() {
  gh api "repos/$R/actions/artifacts?name=$1&per_page=20" -q '
      [.artifacts[] | select(.expired | not)
       | select(.workflow_run.head_repository_id == .workflow_run.repository_id)
       | select(.workflow_run.id != ('"${GITHUB_RUN_ID:-0}"'))]
      | first | .workflow_run.id // empty' 2>/dev/null
}
passed() { # area key -> prints the run that passed these inputs
  local run path
  run="$(marker_run "ci-passed-$1-$2")"
  [[ "$run" =~ ^[0-9]+$ ]] || return 1
  path="$(gh api "repos/$R/actions/runs/$run" -q .path 2>/dev/null)"
  [[ "$path" == "$WORKFLOW_PATH" ]] || return 1
  echo "$run"
}
running() { # area key -> prints another run of this workflow checking these inputs now
  local run info
  run="$(marker_run "ci-running-$1-$2")"
  [[ "$run" =~ ^[0-9]+$ ]] || return 1
  info="$(gh api "repos/$R/actions/runs/$run" -q '"\(.path) \(.status)"' 2>/dev/null)"
  [[ "$info" == "$WORKFLOW_PATH "* && "$info" != *" completed" ]] || return 1
  echo "$run"
}

declare -A key reused twin
areas=()
for pair in "$@"; do
  area="${pair%%=*}" key[$area]="${pair#*=}" reused[$area]=false
  areas+=("$area")
  [[ "${key[$area]}" =~ ^[0-9a-f]{40}$ ]] || continue
  if run="$(passed "$area" "${key[$area]}")"; then
    reused[$area]=true
    echo "$area: these inputs passed in run $run (https://github.com/$R/actions/runs/$run)." >&2
  fi
done

# The areas this run would still check, and whether each one is being checked elsewhere already.
pending=()
for area in "${areas[@]}"; do
  [[ "${reused[$area]}" == true || ! "${key[$area]}" =~ ^[0-9a-f]{40}$ ]] && continue
  [[ " ${WANTED_AREAS:-${areas[*]}} " == *" $area "* ]] || continue
  pending+=("$area")
done
all_twinned=$(( ${#pending[@]} > 0 ))
for area in "${pending[@]}"; do
  if run="$(running "$area" "${key[$area]}")"; then twin[$area]=$run; else all_twinned=0; fi
done
if (( all_twinned )); then
  SECONDS=0
  echo "Every area left to check is being checked by another run already; waiting for it." >&2
  for area in "${pending[@]}"; do
    echo "$area: run ${twin[$area]} (https://github.com/$R/actions/runs/${twin[$area]}) has these inputs." >&2
  done
  while (( ${#pending[@]} > 0 && SECONDS < WAIT_LIMIT )); do
    sleep 20
    left=()
    for area in "${pending[@]}"; do
      if run="$(passed "$area" "${key[$area]}")"; then
        reused[$area]=true
        echo "$area: run $run passed these inputs after ${SECONDS}s." >&2
        continue
      fi
      status="$(gh api "repos/$R/actions/runs/${twin[$area]}" -q .status 2>/dev/null)"
      if [[ "$status" == completed ]] && ! passed "$area" "${key[$area]}" >/dev/null; then
        echo "$area: run ${twin[$area]} ended without passing; checking it here." >&2
        continue
      fi
      left+=("$area")
    done
    pending=("${left[@]}")
    # Once one area has to run here anyway, waiting no longer saves this run anything.
    for area in "${areas[@]}"; do
      if [[ " ${WANTED_AREAS:-${areas[*]}} " == *" $area "* && "${reused[$area]}" != true \
            && " ${pending[*]} " != *" $area "* && "${key[$area]}" =~ ^[0-9a-f]{40}$ ]]; then
        pending=()
      fi
    done
  done
  (( ${#pending[@]} > 0 )) && echo "Stopped waiting after ${SECONDS}s." >&2
fi

result=""
for area in "${areas[@]}"; do
  [[ "${reused[$area]}" == true ]] || echo "$area: no earlier pass with these inputs, running its checks." >&2
  result+="reused_$area=${reused[$area]}"$'\n'
done
printf '%s' "$result"
[[ -n "${GITHUB_OUTPUT:-}" ]] && printf '%s' "$result" >> "$GITHUB_OUTPUT"
exit 0
