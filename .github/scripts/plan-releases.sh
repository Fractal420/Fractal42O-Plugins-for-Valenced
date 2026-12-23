#!/usr/bin/env bash
# Plans releases against the pool and outputs how many there are and the Gradle package tasks.

set -euo pipefail
# shellcheck source=.github/scripts/lib.sh
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

bun run plan-releases --pool "$POOL_CHECKOUT/pool" --out "$PLAN"

echo "count=$(jq 'length' "$PLAN")" >> "$GITHUB_OUTPUT"

# Matches taskSuffix() in build.gradle.kts: `chat-bubbles` -> `ChatBubbles`.
task_suffix() {
    local name="$1" out="" part
    local -a parts
    name="${name//[^A-Za-z0-9]/-}"
    IFS='-' read -ra parts <<< "$name"
    for part in "${parts[@]}"; do
        [ -n "$part" ] || continue
        out+="${part^}"
    done
    printf '%s' "$out"
}

tasks=()
while IFS= read -r name; do
    [ -n "$name" ] || continue
    tasks+=("package$(task_suffix "$name")")
done < <(jq -r '.[].name' "$PLAN")
echo "tasks=${tasks[*]:-}" >> "$GITHUB_OUTPUT"
