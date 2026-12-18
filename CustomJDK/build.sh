#!/usr/bin/env bash
set -euo pipefail
base=${1:-${JAVA_HOME:?Pass the path to a full OpenJDK 25 installation}}
base=$(realpath "$base")
profile=${2:+$(realpath "$2")}
cd "$(dirname "$0")"
grep -q '^JAVA_VERSION="25\.' "$base/release"
[[ ! -e jdk ]] || { echo "Move the existing jdk directory before rebuilding." >&2; exit 1; }
stage="jdk.tmp.$$"
modules=$("$base/bin/java" --list-modules | cut -d@ -f1 | grep -Ev '^(jdk.jlink|jdk.jpackage)$' | paste -sd,)
plugins=()
if [[ -n "$profile" ]]; then
  [[ -s "$profile" ]]
  work=$(mktemp -d)
  "$base/bin/jimage" extract --dir="$work" --include 'glob:**/default_jli_trace.txt' "$base/lib/modules"
  default="$work/jdk.jlink/jdk/tools/jlink/internal/plugins/default_jli_trace.txt"
  # Keep upstream method forms and add the client's JVM-generated signatures.
  {
    sed 's/ (.*)$//' "$default"
    sed -nE 's/^@lambda-form-invoker (\[(LF|SPECIES)_RESOLVE\] java\.lang\.invoke\.[a-zA-Z0-9.$_ ]+)$/\1/p' "$profile"
  } | grep -E '^\[(LF|SPECIES)_RESOLVE\] java\.lang\.invoke\.' | awk '!seen[$0]++' > "$work/forms"
  plugins+=("--generate-jli-classes=@$work/forms")
  wc -l "$work/forms"
fi
"$base/bin/jlink" "${plugins[@]}" -J-Xmx512m --add-modules "$modules" --output "$stage" \
  --add-options='-XX:+UseCompactObjectHeaders -XX:G1PeriodicGCInterval=30000'
cp "$base/lib/src.zip" "$stage/lib/"
cp -r "$base/include/." "$stage/include/"
if [[ -n "$profile" ]]; then
  # Only archive classes present in this image. Exclude custom loaders, paths and application data.
  "$base/bin/jimage" list "$stage/lib/modules" | awk '/[.]class$/ {sub(/[.]class$/, "", $1);print $1}' > "$work/available"
  awk 'NR==FNR {jdk[$1]=1;next} $1 in jdk && !seen[$1]++ {print $1}' "$work/available" "$profile" > "$work/classes"
  sed "s/^/@lambda-form-invoker /" "$work/forms" > "$work/invokers"
  cat "$stage/lib/classlist" "$work/classes" "$work/invokers" | awk '!seen[$0]++' > "$work/combined"
  wc -l "$work/classes"
  "$stage/bin/java" -Xshare:dump -XX:SharedClassListFile="$work/combined" 2>&1 | tee "$work/dump.log"
  if grep -Fq "[error]" "$work/dump.log"; then exit 1; fi
else
  "$stage/bin/java" -Xshare:dump
fi
"$stage/bin/java" -Xshare:on -version
"$stage/bin/javac" -version
mv -T "$stage" jdk
