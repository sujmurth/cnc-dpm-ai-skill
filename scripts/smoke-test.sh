#!/bin/sh
# Runs a package's ParserSmokeTest against the CNC runtime libraries in lib/runtime.
# Build the package first (mvn package).
#
# Usage: scripts/smoke-test.sh <package-dir> <fully.qualified.TestClass>
set -eu

DIR=${1:?usage: $0 <package-dir> <test-class>}
CLASS=${2:?usage: $0 <package-dir> <test-class>}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
[ -d "$ROOT/lib/runtime" ] || { echo "lib/runtime is missing; run scripts/fetch-cnc-libs.sh first" >&2; exit 1; }
[ -d "$DIR/target/test-classes" ] || { echo "$DIR is not built; run mvn -f $DIR/pom.xml clean package" >&2; exit 1; }
exec java -cp "$DIR/target/classes:$DIR/target/test-classes:$ROOT/lib/runtime/*" "$CLASS"
