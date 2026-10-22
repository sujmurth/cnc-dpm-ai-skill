#!/bin/sh
# Uses DPM libraries you already have (for example the lib/ folder of a Cisco CX DPM
# starter project) instead of copying them from CNC.
#
# Usage: scripts/use-local-libs.sh <folder-with-parser-api-jar> [code-checker.jar]
set -eu

SRC=${1:?usage: $0 <folder-with-parser-api-jar> [code-checker.jar]}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
LIB="$ROOT/lib"
mkdir -p "$LIB"
for name in parser-api performance-models performance-misc; do
    jar=$(ls "$SRC/$name"-[0-9]*.jar 2>/dev/null | head -1 || true)
    [ -n "$jar" ] || { echo "Missing $name-<version>.jar in $SRC" >&2; exit 1; }
    cp "$jar" "$LIB/$name.jar"
    echo "lib/$name.jar <- $jar"
done
if [ $# -ge 2 ]; then
    cp "$2" "$LIB/code-checker.jar"
    echo "lib/code-checker.jar <- $2"
fi
echo "Compile libraries ready. For smoke tests also populate lib/runtime/ (see docs/06-dependencies.md)."
