#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
compose=(docker compose --env-file scripts/browser-e2e/empty.env -p gjlearn-browser -f scripts/browser-e2e/compose.yml)

case "${1:-}" in
    down) "${compose[@]}" down -v; exit ;;
    up) ;;
    *) echo 'Usage: bash scripts/browser-e2e.sh up|down' >&2; exit 2 ;;
esac

python=python3
if [[ "$OSTYPE" == msys* ]]; then python=python; fi
bash gradlew -I scripts/browser-e2e/stage.gradle stageBrowserE2e
if [[ -n "$("${compose[@]}" ps -aq)" ]]; then
    echo 'An existing browser stack must be shut down first.' >&2
    exit 1
fi
trap '"${compose[@]}" logs --tail=100 api db; "${compose[@]}" down -v' EXIT
"${compose[@]}" up -d
for attempt in {1..120}; do
    if [[ -z "$("${compose[@]}" ps --status running -q api)" ]]; then
        echo 'Browser server exited during startup.' >&2
        exit 1
    fi
    if "$python" scripts/browser-e2e/smoke.py; then
        trap - EXIT
        exit 0
    fi
    sleep 2
done
echo 'Browser API failed to become ready.' >&2
exit 1
