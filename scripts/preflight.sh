#!/bin/sh
# Runs every check a DPM package must pass before it is uploaded to CNC.
#
# Usage: scripts/preflight.sh <package-dir>
#   1. Static validation   (scripts/validate_package.py)
#   2. Maven build         (build.sh if present, else mvn clean package)
#   3. Parser smoke test   (ParserSmokeTest, if the package has one)
#   4. Archive layout      (common/<artifact>.zip with bin/jars, custompolicy, customprofile)
#   5. CNC code checker    (every jar inside the archive)
set -eu

PKG=$(cd "${1:?usage: $0 <package-dir>}" && pwd)
ROOT=$(cd "$(dirname "$0")/.." && pwd)
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
step() { printf '\n[%s] %s\n' "$1" "$2"; }
fail() { printf 'PREFLIGHT FAILED: %s\n' "$1" >&2; exit 1; }

[ -f "$ROOT/lib/parser-api.jar" ] || fail "lib/parser-api.jar missing (scripts/fetch-cnc-libs.sh <cnc-host>)"

step 1/5 "Static validation"
python3 "$ROOT/scripts/validate_package.py" "$PKG" || fail "validator reported errors"

step 2/5 "Build"
if [ -f "$PKG/build.sh" ]; then
    sh "$PKG/build.sh" -q || fail "build.sh failed"
else
    mvn -q -f "$PKG/pom.xml" clean package || fail "mvn clean package failed"
fi
ARCHIVE=$(ls "$PKG"/target/*.tar.gz 2>/dev/null | head -1)
[ -n "$ARCHIVE" ] || fail "no target/*.tar.gz produced"
echo "built $ARCHIVE"

step 3/5 "Parser smoke test"
TEST=$(find "$PKG/src/test/java" -name ParserSmokeTest.java 2>/dev/null | head -1 || true)
if [ -n "$TEST" ]; then
    CLASS=$(echo "${TEST#"$PKG/src/test/java/"}" | sed 's#\.java$##; s#/#.#g')
    sh "$ROOT/scripts/smoke-test.sh" "$PKG" "$CLASS" 2>&1 | grep -v '^SLF4J' | tail -3
    sh "$ROOT/scripts/smoke-test.sh" "$PKG" "$CLASS" >/dev/null 2>&1 || fail "smoke test failed"
else
    echo "no ParserSmokeTest in this package (bundle?) - run the smoke tests of the bundled packages"
fi

step 4/5 "Archive layout"
tar xzf "$ARCHIVE" -C "$WORK"
ZIP=$(ls "$WORK"/common/*.zip 2>/dev/null | head -1)
[ -n "$ZIP" ] || fail "archive must contain common/<artifact>.zip"
mkdir "$WORK/z" && unzip -q "$ZIP" -d "$WORK/z"
for d in bin/jars custompolicy customprofile; do
    [ -n "$(find "$WORK/z/$d" -type f 2>/dev/null)" ] || fail "zip has no files under $d/"
done
for jar in "$WORK"/z/bin/jars/*.jar; do
    if unzip -l "$jar" | awk '{print $4}' | grep -q '^com/cisco/epnm/'; then
        fail "$(basename "$jar") bundles Cisco CNC classes; CNC libraries must stay provided/system scope"
    fi
done
(cd "$WORK/z" && find . -type f | sed 's#^\./#  #' | sort)

step 5/5 "CNC code checker"
for jar in "$WORK"/z/bin/jars/*.jar; do
    out=$(sh "$ROOT/scripts/code-check.sh" "$jar" 2>&1) || { echo "$out"; fail "code checker failed on $(basename "$jar")"; }
    echo "$out" | grep -q 'jar is safe without warnings' || { echo "$out"; fail "code checker warnings on $(basename "$jar")"; }
    echo "$(basename "$jar"): jar is safe without warnings"
done

printf '\nPREFLIGHT PASSED - ready to upload: %s\n' "$ARCHIVE"
