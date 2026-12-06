#!/usr/bin/env bash
# Samples the memory of a GUI run. macOS: resident RSS and the physical footprint (the number
# Activity Monitor shows). Linux: RSS only.
# Gate protocol (#17): MEMORY_WAIT_SECONDS=30 bash scripts/memory-smoke.sh target/ports-gui/bin/ports-gui
# Usage: bash scripts/memory-smoke.sh ./mvnw -q javafx:run
set -euo pipefail

if [ "$#" -eq 0 ]; then
  echo "usage: $0 <command...>" >&2
  exit 2
fi

WAIT_SECONDS="${MEMORY_WAIT_SECONDS:-8}"
CMD=("$@")

has_footprint=0
if command -v footprint >/dev/null 2>&1; then
  has_footprint=1
fi

echo "[memory] start: ${CMD[*]}"
"${CMD[@]}" >/tmp/ports-gui-memory.log 2>&1 &
ROOT_PID=$!

cleanup() {
  pkill -P "$ROOT_PID" 2>/dev/null || true
  kill "$ROOT_PID" 2>/dev/null || true
}
trap cleanup EXIT

sleep "$WAIT_SECONDS"

if ! kill -0 "$ROOT_PID" 2>/dev/null; then
  echo "[memory] process exited early; log:" >&2
  tail -20 /tmp/ports-gui-memory.log >&2 || true
  exit 1
fi

collect_descendants() {
  local pid="$1"
  echo "$pid"
  for child in $(pgrep -P "$pid" 2>/dev/null || true); do
    collect_descendants "$child"
  done
}

# Physical footprint in MB for one live process, printed by /usr/bin/footprint.
footprint_mb() {
  local pid="$1"
  local line value unit
  line=$(footprint -p "$pid" 2>/dev/null | grep -o 'Footprint: [0-9.]* [KM]B' | head -1 || true)
  [ -z "$line" ] && { echo ""; return; }
  value=$(echo "$line" | awk '{print $2}')
  unit=$(echo "$line" | awk '{print $3}')
  case "$unit" in
    KB) awk -v v="$value" 'BEGIN { printf "%.1f", v / 1024 }' ;;
    *) awk -v v="$value" 'BEGIN { printf "%.1f", v }' ;;
  esac
}

root_args=$(ps -o args= -p "$ROOT_PID" 2>/dev/null || true)
exclude_root=0
case "$root_args" in
  *mvn*|*maven*) exclude_root=1 ;;
esac

total_kb=0
total_footprint=0
measured_footprint=0
if [ "$has_footprint" = "1" ]; then
  printf '%-8s %8s %10s  %s\n' "PID" "RSS(MB)" "FOOT(MB)" "COMMAND"
else
  printf '%-8s %8s  %s\n' "PID" "RSS(MB)" "COMMAND"
fi
while read -r pid; do
  [ -z "$pid" ] && continue
  rss_kb=$(ps -o rss= -p "$pid" 2>/dev/null | tr -d ' ' || true)
  [ -z "$rss_kb" ] && continue
  cmd=$(ps -o comm= -p "$pid" 2>/dev/null || true)
  if [ "$exclude_root" = "1" ] && [ "$pid" = "$ROOT_PID" ]; then
    label="(build tool, excluded)"
    foot=""
  else
    total_kb=$((total_kb + rss_kb))
    label="$cmd"
    foot=""
    if [ "$has_footprint" = "1" ]; then
      foot=$(footprint_mb "$pid")
      if [ -n "$foot" ]; then
        total_footprint=$(awk -v a="$total_footprint" -v b="$foot" 'BEGIN { printf "%.1f", a + b }')
        measured_footprint=$((measured_footprint + 1))
      fi
    fi
  fi
  if [ "$has_footprint" = "1" ]; then
    awk -v pid="$pid" -v kb="$rss_kb" -v foot="$foot" -v cmd="$label" \
      'BEGIN { printf "%-8s %8.1f %10s  %s\n", pid, kb / 1024, (foot == "" ? "-" : foot), cmd }'
  else
    awk -v pid="$pid" -v kb="$rss_kb" -v cmd="$label" \
      'BEGIN { printf "%-8s %8.1f  %s\n", pid, kb / 1024, cmd }'
  fi
done < <(collect_descendants "$ROOT_PID")

awk -v kb="$total_kb" -v secs="$WAIT_SECONDS" \
  'BEGIN { printf "\n[memory] total RSS: %.1f MB (waited %ss)\n", kb / 1024, secs }'
if [ "$measured_footprint" -gt 0 ]; then
  awk -v mb="$total_footprint" -v secs="$WAIT_SECONDS" \
    'BEGIN { printf "[memory] total footprint: %.1f MB (gate metric on macOS, waited %ss)\n", mb, secs }'
fi
echo "[memory] log: /tmp/ports-gui-memory.log"
