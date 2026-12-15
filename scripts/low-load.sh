#!/usr/bin/env bash
# Linux workstation helper. The limits apply to this process tree, not independent Docker services.
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/use-java25.sh
[[ $# -gt 0 ]] || { echo 'Supply one command to run.' >&2; exit 1; }
mkdir -p local-data
exec 9>local-data/low-load.lock
flock -n 9 || { echo 'Another local check is still running.' >&2; exit 1; }
sensor=
for zone in /sys/class/thermal/thermal_zone*; do
  if [[ -r "$zone/type" && $(<"$zone/type") == x86_pkg_temp ]]; then sensor="$zone/temp"; break; fi
done
[[ -r "$sensor" ]] || { echo 'CPU sensor unavailable. No workload started.'; exit 1; }
unit="copyright-check-$$.scope"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -XX:+UseSerialGC -Xmx640m -XX:TieredStopAtLevel=1"
export MAVEN_ARGS="-T 1"
read_temp() {
  read -r temp < "$sensor" && [[ "$temp" =~ ^[0-9]+$ ]] && (( temp > 0 ))
}
# Wait at most a minute for ten consecutive cool readings. Never restart a stopped job.
cool=0
for ((i=0; i<60; i++)); do
  read_temp || { echo 'Cannot read the CPU sensor.'; exit 1; }
  if ((temp <= 70000)); then cool=$((cool + 1)); else cool=0; fi
  if ((cool == 10)); then break; fi
  sleep 1
done
if ((cool < 10)); then echo "No stable startup window. Check deferred."; exit 2; fi
echo "Starting one low-load check at $temp millidegrees"
systemd-run --user --quiet --scope --unit="$unit" -p CPUQuota=10% -p CPUQuotaPeriodSec=10ms -p MemoryMax=1600M nice -n 18 "$@" &
runner=$!
stop_check() {
  systemctl --user stop "$unit" 2>/dev/null || true
  wait "$runner" || true
}
trap 'stop_check; exit 130' INT TERM HUP
peak=$temp
while kill -0 "$runner" 2>/dev/null; do
  sleep 0.5
  if ! read_temp || ((temp >= 80000)); then
    echo "Stopped at CPU limit or unavailable sensor (${temp:-unknown} millidegrees)"
    stop_check
    exit 3
  fi
  if ((temp > peak)); then peak=$temp; fi
done
echo "Peak sampled temperature $peak millidegrees"
wait "$runner"
