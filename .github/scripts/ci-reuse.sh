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
# Needs GH_TOKEN (actions: read) and GITHUB_REPOSITORY.
set -uo pipefail
: "${GITHUB_REPOSITORY:?}"
WORKFLOW_PATH="${WORKFLOW_PATH:-.github/workflows/ci.yml}"

result=""
for pair in "$@"; do
  area="${pair%%=*}" key="${pair#*=}"
  reused=false
  if [[ "$key" =~ ^[0-9a-f]{40}$ ]]; then
    name="ci-passed-$area-$key"
    # Newest unexpired marker of that name from a run of this repository's own branches.
    run="$(gh api "repos/$GITHUB_REPOSITORY/actions/artifacts?name=$name&per_page=20" -q '
        [.artifacts[] | select(.expired | not)
         | select(.workflow_run.head_repository_id == .workflow_run.repository_id)]
        | first | .workflow_run.id // empty' 2>/dev/null)"
    if [[ "$run" =~ ^[0-9]+$ ]]; then
      path="$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$run" -q .path 2>/dev/null)"
      if [[ "$path" == "$WORKFLOW_PATH" ]]; then
        reused=true
        echo "$area: these inputs passed in run $run (https://github.com/$GITHUB_REPOSITORY/actions/runs/$run)." >&2
      fi
    fi
  fi
  [[ "$reused" == true ]] || echo "$area: no earlier pass with these inputs, running its checks." >&2
  result+="reused_$area=$reused"$'\n'
done
printf '%s' "$result"
[[ -n "${GITHUB_OUTPUT:-}" ]] && printf '%s' "$result" >> "$GITHUB_OUTPUT"
exit 0
