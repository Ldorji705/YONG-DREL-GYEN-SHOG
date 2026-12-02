#!/usr/bin/env bash
# One non-GUI load run of "Lottery Test Plan.jmx" with a fresh JTL and HTML report.
#   ./run_load_test.sh <name> <users> <ramp-up s> <seconds after ramp-up>
#   ./run_load_test.sh baseline 5 5 60
#   ./run_load_test.sh moderate 20 10 60
#   ./run_load_test.sh higher 50 20 60
#   ./run_load_test.sh stress 100 30 60      (stops early if errors > 5 % over 30 s)
# Loops are infinite (-Jloops=-1); the scheduler ends the run after ramp-up + steady time.
# Uses a per-run copy of the user's saved plan (prepare_run_plan.py); the saved plan is not changed.
set -euo pipefail
cd "$(dirname "$0")"
NAME=$1 USERS=$2 RAMP=$3 STEADY=$4
JMETER_HOME=${JMETER_HOME:-$HOME/Downloads/apache-jmeter-5.6.3}
mkdir -p results reports
rm -rf "results/$NAME.jtl" "reports/$NAME" "results/watchdog-$NAME.log"

PLAN="results/plan-$NAME.jmx"
# Copy of the user's saved plan with this run's users/ramp-up/duration, infinite loops, View Results Tree disabled
python3 -I prepare_run_plan.py "${PLAN_FILE:-Lottery Test Plan.jmx}" "$PLAN" "$USERS" "$RAMP" $((RAMP + STEADY))
cp test_data.csv results/  # CSV path is relative to the plan file

: > "results/docker-stats-$NAME.txt"
( while true; do
    { echo "=== $(date '+%H:%M:%S') ==="; docker stats --no-stream --format 'table {{.Name}}\t{{.CPUPerc}}\t{{.MemUsage}}\t{{.MemPerc}}'; echo; } >> "results/docker-stats-$NAME.txt"
    sleep 15
  done ) &
STATS=$!

"$JMETER_HOME/bin/jmeter" -n -t "$PLAN" -q ../performance/user.properties \
  -l "results/$NAME.jtl" -j "results/jmeter-$NAME.log" -e -o "reports/$NAME" 2>&1 | tee "results/console-$NAME.txt" &
TEE=$!
if [ "$NAME" = stress ]; then
  sleep 5
  JPID=$(pgrep -f "ApacheJMeter.jar.*results/stress.jtl" | head -1)
  python3 -I ../performance/watchdog.py "$PWD/results/stress.jtl" "$PWD/results/watchdog-stress.log" "$JMETER_HOME/bin" "$JPID" &
fi
wait "$TEE"; kill "$STATS" 2>/dev/null || true; wait 2>/dev/null || true
rm -f results/test_data.csv
echo "done: reports/$NAME/index.html"
