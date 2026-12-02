#!/usr/bin/env bash
# Runs one JMeter scenario in non-GUI mode and builds its HTML report.
#   performance/run-scenario.sh baseline|load|stress
# Needs: Compose stack running, setup-test-data.sh already run.
set -euo pipefail
cd "$(dirname "$0")"

SCENARIO=${1:?usage: run-scenario.sh baseline|load|stress}
JMETER_HOME=${JMETER_HOME:-$HOME/Downloads/apache-jmeter-5.6.3}
JMETER="$JMETER_HOME/bin/jmeter"
. data/test-data.env

case "$SCENARIO" in
  baseline) PROPS=(-Jbaseline.threads=1) ;;
  load)     PROPS=(-Jload.threads=50) ;;
  stress)   PROPS=(-Jstress.step1=50 -Jstress.step2=50 -Jstress.step3=100 -Jstress.step4=200) ;;
  *) echo "unknown scenario $SCENARIO"; exit 1 ;;
esac

rm -rf "results-$SCENARIO.jtl" "report-$SCENARIO" "jmeter-$SCENARIO.log" "stress-watchdog.log"
[ "$SCENARIO" = stress ] || true

# docker stats sampler (load and stress only): one snapshot every 30 s
STATS_PID=""
if [ "$SCENARIO" != baseline ]; then
  : > "docker-stats-$SCENARIO.txt"
  ( while true; do
      { echo "=== $(date '+%Y-%m-%d %H:%M:%S') ==="
        docker stats --no-stream --format 'table {{.Name}}\t{{.CPUPerc}}\t{{.MemUsage}}\t{{.MemPerc}}'
        echo; } >> "docker-stats-$SCENARIO.txt"
      sleep 30
    done ) &
  STATS_PID=$!
fi

"$JMETER" -n -t lottery-test-plan.jmx -q user.properties "${PROPS[@]}" -JeventId="$EVENT_ID" \
  -l "results-$SCENARIO.jtl" -j "jmeter-$SCENARIO.log" -e -o "report-$SCENARIO" \
  2>&1 | tee "console-$SCENARIO.txt" &
TEE_PID=$!

if [ "$SCENARIO" = stress ]; then
  sleep 5
  JPID=$(pgrep -f "ApacheJMeter.jar.*results-stress.jtl" | head -1)
  python3 -I watchdog.py "$PWD/results-stress.jtl" "$PWD/stress-watchdog.log" "$JMETER_HOME/bin" "$JPID" &
fi

wait "$TEE_PID"
[ -n "$STATS_PID" ] && kill "$STATS_PID" 2>/dev/null || true
wait 2>/dev/null || true
echo "Finished $SCENARIO. Report: performance/report-$SCENARIO/index.html"
