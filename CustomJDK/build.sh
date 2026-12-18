#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
base=${1:-${JAVA_HOME:?Pass the path to a full OpenJDK 25 installation}}
base=$(realpath "$base")
grep -q '^JAVA_VERSION="25\.' "$base/release"
[[ ! -e jdk ]] || { echo "Move the existing jdk directory before rebuilding." >&2; exit 1; }
stage="jdk.tmp.$$"
modules=$("$base/bin/java" --list-modules | cut -d@ -f1 | grep -Ev '^(jdk.jlink|jdk.jpackage)$' | paste -sd,)
"$base/bin/jlink" -J-Xmx512m --add-modules "$modules" --output "$stage" \
  --add-options='-XX:+UseCompactObjectHeaders -XX:+UseStringDeduplication -XX:G1PeriodicGCInterval=30000 -XX:MinHeapFreeRatio=20 -XX:MaxHeapFreeRatio=40'
cp "$base/lib/src.zip" "$stage/lib/"
cp -r "$base/include/." "$stage/include/"
"$stage/bin/java" -Xshare:dump
"$stage/bin/java" -Xshare:on -version
"$stage/bin/javac" -version
mv -T "$stage" jdk
