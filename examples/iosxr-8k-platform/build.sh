#!/bin/sh
set -eu

cd "$(dirname "$0")"
bundle_dir=$(pwd)

for collector in iosxr-drop-counters iosxr-8k-npu-resources; do
    mvn -f "$bundle_dir/../$collector/pom.xml" "$@" clean package
done

mvn -f "$bundle_dir/pom.xml" "$@" clean package
