#!/usr/bin/env bash
# Runs the Maxful benchmark. Usage: ./bench.sh [profile=all|vanilla] [seconds=30] [config.json]
#   JFR=1      also record a Java Flight Recorder profile to run/<profile>.jfr
#   PATHMODE=ground  low terrain-following path instead of the high circle
#   BENCH_VIEW=minecraft:the_end,75,75,0,90,0  fixed dimension,x,y,z,yaw,pitch in the local benchmark world
#   SHOTS=1    save a screenshot at 8, 16 and 24 s to run/screenshots/
#   SERVER=127.0.0.1:25579  join a dedicated benchmark server with creative flight
#   MIN_FPS=300  fail if average FPS falls below this threshold
#   BENCH_RECORDING=1  apply the recording video preset (start OBS separately)
#   BENCH_WINDOW=1279x719  request an explicit client window size
#   BENCH_RUN_DIR=run/perf-1440  keep benchmark options, saves, and logs in a separate instance
#   VISIBLE=1  show the game window (default: render on an invisible KWin virtual screen, still GPU-accelerated)
# On hybrid-GPU laptops the game is put on the NVIDIA GPU so the iGPU is free for Maxful's compute work.
set -euo pipefail
cd "$(dirname "$0")"
profile="${1:-all}"; secs="${2:-30}"; cfg="${3:-}"
extra=()
if [[ "${BENCH_RECORDING:-}" == 1 ]]; then extra+=(-PbenchRecording=true); fi
run_dir="${BENCH_RUN_DIR:-run}"
extra+=(-PbenchRunDir="$run_dir")
virtual_width=1280
virtual_height=720
if [ -n "$cfg" ]; then profile="$(basename "$cfg" .json)"; extra+=(-PbenchConfig="$cfg"); fi
if [ -n "${JFR:-}" ]; then extra+=(-Pjfr="$profile"); fi
# PATHMODE=ground: low terrain-following flight inland (lots of occlusion); default: high circle over spawn
if [ -n "${SHOTS:-}" ]; then extra+=(-PbenchShots=1); fi
if [ -n "${PATHMODE:-}" ]; then extra+=(-PbenchPath="$PATHMODE"); fi
if [ -n "${BENCH_VIEW:-}" ]; then extra+=(-PbenchView="$BENCH_VIEW"); fi
if [ -n "${SERVER:-}" ]; then
	# A fresh offline player starts at the server's configured spawn instead of a previous run's endpoint.
	printf -v bench_user 'Mx%08x%05x' "$(date +%s)" "$$"
	extra+=(-PbenchServer="$SERVER" -PbenchUser="${BENCH_USER:-$bench_user}")
fi
if [[ -n "${BENCH_WINDOW:-}" ]]; then
	if [[ ! "$BENCH_WINDOW" =~ ^[1-9][0-9]*x[1-9][0-9]*$ ]]; then
		echo "BENCH_WINDOW must use WIDTHxHEIGHT" >&2
		exit 2
	fi
	extra+=(-PbenchWindow="$BENCH_WINDOW")
	# Leave room for Xwayland window decorations so they do not shrink the requested framebuffer.
	virtual_width=$(( ${BENCH_WINDOW%x*} + 64 ))
	virtual_height=$(( ${BENCH_WINDOW#*x} + 64 ))
fi
if [[ -n "${MIN_FPS:-}" && ! "$MIN_FPS" =~ ^[0-9]+([.][0-9]+)?$ ]]; then
	echo "MIN_FPS must be a number" >&2
	exit 2
fi
mkdir -p -- "$run_dir"
if command -v nvidia-smi >/dev/null 2>&1; then
	export __NV_PRIME_RENDER_OFFLOAD=1 __GLX_VENDOR_LIBRARY_NAME=nvidia
fi
run=(./gradlew runBench -PbenchSeconds="$secs" -Pprofile="$profile" "${extra[@]}" --no-daemon --offline --console=plain)
if [ -z "${VISIBLE:-}" ] && command -v kwin_wayland >/dev/null 2>&1; then
	# nested compositor with no on-screen output; the game gets its own Xwayland display inside it
	kwin_wayland --virtual --width "$virtual_width" --height "$virtual_height" --xwayland --socket "maxful-bench-$$" \
		--exit-with-session "$(printf '%q ' "${run[@]}")" > "$run_dir/bench-$profile.log" 2>&1 || true
else
	"${run[@]}" > "$run_dir/bench-$profile.log" 2>&1
fi
if ! result=$(grep 'Benchmark result: avg ' "$run_dir/bench-$profile.log" | tail -1) || [ -z "$result" ]; then
	echo "No benchmark result. See $run_dir/bench-$profile.log" >&2
	exit 1
fi
echo "$result"
if [ -n "${MIN_FPS:-}" ]; then
	fps=$(sed -E 's/.*Benchmark result: avg ([0-9.]+) fps.*/\1/' <<< "$result")
	if ! awk -v fps="$fps" -v min="$MIN_FPS" 'BEGIN { exit !(fps+0 >= min+0) }'; then
		echo "Average FPS $fps fell below $MIN_FPS" >&2
		exit 1
	fi
fi
