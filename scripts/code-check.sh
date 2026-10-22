#!/bin/sh
# Runs CNC's code checker (the same check CNC applies on upload) on parser jars.
#
# Usage: scripts/code-check.sh <parser.jar> [more.jar ...]
set -eu

ROOT=$(cd "$(dirname "$0")/.." && pwd)
CHECKER="$ROOT/lib/code-checker.jar"
[ -f "$CHECKER" ] || { echo "lib/code-checker.jar is missing; run scripts/fetch-cnc-libs.sh first" >&2; exit 1; }
[ $# -gt 0 ] || { echo "usage: $0 <parser.jar> [more.jar ...]" >&2; exit 1; }
# The checker logs to ${LOG_PATH}/code-checker.log; keep that out of the repository.
export LOG_PATH="${LOG_PATH:-${TMPDIR:-/tmp}}"
status=0
for jar in "$@"; do
    echo "== $jar"
    java -jar "$CHECKER" "$jar" || status=1
done
exit $status
