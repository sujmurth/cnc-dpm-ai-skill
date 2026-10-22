#!/bin/sh
# Copies the DPM parser libraries and code checker from YOUR OWN Crosswork Network
# Controller into ./lib (git-ignored). Nothing is downloaded from the internet.
#
# Usage: scripts/fetch-cnc-libs.sh <cnc-host> [ssh-user]
#   The SSH user needs sudo rights for kubectl on the CNC node (for example cw-admin).
#   You will be prompted for the SSH password. Set SSH="sshpass -e ssh" to automate.
set -eu

HOST=${1:?usage: $0 <cnc-host> [ssh-user]}
USER_NAME=${2:-cw-admin}
SSH=${SSH:-ssh}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
LIB="$ROOT/lib"
RUNTIME="$LIB/runtime"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

remote() {
    # shellcheck disable=SC2029
    $SSH -o StrictHostKeyChecking=accept-new "$USER_NAME@$HOST" "$1"
}

KUBECTL='sudo kubectl --kubeconfig /etc/kubernetes/admin.conf -n default'
echo "Finding the performance service pod on $HOST ..."
POD=$(remote "$KUBECTL get pods -o name | grep cw-performance-service | head -1")
[ -n "$POD" ] || { echo "No cw-performance-service pod found" >&2; exit 1; }
echo "Using $POD"

echo "Copying performance-service.jar (about 170 MB) ..."
remote "$KUBECTL exec $POD -- cat /opt/robot/bin/performance-service.jar" > "$WORK/performance-service.jar"
CHECKER=$(remote "$KUBECTL exec $POD -- sh -c 'ls /opt/robot/bin/code-checker*.jar | head -1'")
echo "Copying $CHECKER ..."
remote "$KUBECTL exec $POD -- cat $CHECKER" > "$WORK/code-checker.jar"

mkdir -p "$RUNTIME"
cd "$WORK"
unzip -q -o performance-service.jar 'BOOT-INF/lib/*' -d extracted
SRC=extracted/BOOT-INF/lib
for pattern in parser-api- performance-models- performance-misc- mp-collectors- robot_api- \
    jackson-core- jackson-databind- jackson-annotations- jackson-dataformat-xml- stax2-api- woodstox-core- \
    slf4j-api- commons-lang3- gson- guava- protobuf-java- protobuf-java-util- \
    org.apache.servicemix.bundles.kafka-clients-; do
    for jar in "$SRC"/"$pattern"[0-9]*.jar; do
        [ -f "$jar" ] && cp "$jar" "$RUNTIME/"
    done
done

for name in parser-api performance-models performance-misc; do
    jar=$(ls "$RUNTIME/$name"-[0-9]*.jar | head -1)
    cp "$jar" "$LIB/$name.jar"
    echo "lib/$name.jar  <- $(basename "$jar")"
done
cp "$WORK/code-checker.jar" "$LIB/code-checker.jar"
echo "lib/code-checker.jar <- $(basename "$CHECKER")"
echo "lib/runtime/: $(ls "$RUNTIME" | wc -l | tr -d ' ') jars for local smoke tests"
