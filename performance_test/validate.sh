#!/usr/bin/env bash
# One non-GUI validation run of "Lottery Test Plan.jmx" (1 user, 1 loop as saved in the plan).
#   ./validate.sh <name>   -> results/validation-<name>.jtl, and prints one line per request
set -euo pipefail
cd "$(dirname "$0")"
OUT="results/validation-$1.jtl"; mkdir -p results; rm -f "$OUT"
"${JMETER_HOME:-$HOME/Downloads/apache-jmeter-5.6.3}/bin/jmeter" -n -t "Lottery Test Plan.jmx" -l "$OUT" -j "results/validation-$1.log" ${2:-} >/dev/null 2>&1
python3 -I - "$OUT" <<'PY'
import csv, sys
rows = list(csv.DictReader(open(sys.argv[1])))
for r in rows:
    print(f"  {'PASS' if r['success']=='true' else 'FAIL'}  {r['label']:<26} HTTP {r['responseCode'] or '-':>4} {r['elapsed']:>5} ms  {r['failureMessage'][:70]}")
print(f"  => {sum(r['success']=='true' for r in rows)}/{len(rows)} passed")
PY
