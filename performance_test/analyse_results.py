#!/usr/bin/env python3
"""Builds the result tables for README.md from the four load runs.
   python3 analyse_results.py > results/analysis.md

* Per-request tables: reports/<run>/statistics.json (JMeter's own numbers, same as the HTML dashboard).
  pct1/pct2/pct3 = 90th/95th/99th percentile.
* Comparison table: the Total row of statistics.json (JMeter leaves the transaction sample out of Total).
* 10-second window table: computed from the .jtl with a nearest-rank p95 (can differ from JMeter by a few ms).
* Errors are split into HTTP failures and Duration Assertion failures (> 1000 ms).
"""
import csv, json, math, re
from collections import Counter, defaultdict
from pathlib import Path

HERE = Path(__file__).parent
RUNS = [("baseline", 5), ("moderate", 20), ("higher", 50), ("stress", 100)]
TX = "Ticket Purchase Workflow"
ORDER = ["POST Login", "GET List lottery events", "GET View event", "GET Ticket availability", "POST Reserve ticket", TX, "Total"]


def pct(v, p):
    v = sorted(v)
    return v[max(0, math.ceil(p / 100 * len(v)) - 1)] if v else 0


def jtl(run):
    return list(csv.DictReader(open(HERE / "results" / f"{run}.jtl", newline="")))


def summary(rows):
    el = [int(r["elapsed"]) for r in rows]
    t0 = min(int(r["timeStamp"]) for r in rows)
    t1 = max(int(r["timeStamp"]) + int(r["elapsed"]) for r in rows)
    return dict(n=len(el), avg=sum(el) / len(el), med=pct(el, 50), p90=pct(el, 90), p95=pct(el, 95), p99=pct(el, 99),
                mx=max(el), err=100 * sum(r["success"] != "true" for r in rows) / len(rows), tput=len(el) / ((t1 - t0) / 1000))


def kind(r):
    m = r["failureMessage"] or ""
    if "longer than" in m or "duration" in m.lower():
        return "slower than 1000 ms (Duration Assertion)"
    return f"HTTP {r['responseCode'] or 'none'} {(r['responseMessage'] or m)[:50]}".strip()


print("## Comparison (JMeter 'Total' row = all HTTP requests; the transaction sample is not included)\n")
print("| Run | Users | Samples | Avg | Median | 90th | 95th | 99th | Max | Error % | Throughput/s |")
print("|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|")
for run, users in RUNS:
    st = HERE / "reports" / run / "statistics.json"
    if not st.exists():
        print(f"| {run} | {users} | not run |"); continue
    t = json.loads(st.read_text())["Total"]
    print(f"| {run.capitalize()} | {users} | {t['sampleCount']} | {t['meanResTime']:.0f} | {t['medianResTime']:.0f} | {t['pct1ResTime']:.0f} | "
          f"{t['pct2ResTime']:.0f} | {t['pct3ResTime']:.0f} | {t['maxResTime']:.0f} | {t['errorPct']:.2f} | {t['throughput']:.2f} |")

for run, users in RUNS:
    st = HERE / "reports" / run / "statistics.json"
    if not st.exists():
        continue
    s = json.loads(st.read_text())
    print(f"\n## {run.capitalize()} ({users} users) – per request (statistics.json)\n")
    print("| Request | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput/s |")
    print("|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|")
    for k in ORDER:
        if k in s:
            r = s[k]
            name = "**Total (HTTP requests)**" if k == "Total" else (f"_{k} (transaction)_" if k == TX else k)
            print(f"| {name} | {r['sampleCount']} | {r['meanResTime']:.0f} | {r['medianResTime']:.0f} | {r['pct1ResTime']:.0f} | "
                  f"{r['pct2ResTime']:.0f} | {r['pct3ResTime']:.0f} | {r['minResTime']:.0f} | {r['maxResTime']:.0f} | {r['errorPct']:.2f} | {r['throughput']:.2f} |")
    rows = jtl(run)
    # cross-check our percentile rule against JMeter for one label
    login = [int(r["elapsed"]) for r in rows if r["label"] == "POST Login"]
    chk = "matches" if "POST Login" in s and pct(login, 95) == round(s["POST Login"]["pct2ResTime"]) else "differs"
    fails = Counter((r["label"], kind(r)) for r in rows if r["success"] != "true")
    print(f"\nFailures: {sum(fails.values()) or 'none'}" + ("" if not fails else ""))
    for (l, k), n in fails.most_common(12):
        print(f"- {l}: {k} × {n}")
    # when did requests get slow? 10-second windows
    t0 = min(int(r["timeStamp"]) for r in rows)
    win = defaultdict(list)
    for r in rows:
        if r["label"] != TX:
            win[(int(r["timeStamp"]) - t0) // 10000].append(r)
    print(f"\n10-second windows (p95 per request, ms; users = active threads):  [nearest-rank p95; may differ from JMeter by a few ms]\n")
    print("| t (s) | users | Login | List | View | Availability | Reserve | errors |")
    print("|---:|---:|---:|---:|---:|---:|---:|---:|")
    for w in sorted(win):
        rs = win[w]
        by = defaultdict(list)
        for r in rs:
            by[r["label"]].append(int(r["elapsed"]))
        u = max(int(r["allThreads"]) for r in rs)
        cells = [str(pct(by[k], 95)) if by[k] else "-" for k in ORDER[:5]]
        print(f"| {w*10}–{w*10+10} | {u} | " + " | ".join(cells) + f" | {sum(r['success'] != 'true' for r in rs)} |")

for run, _ in RUNS:
    f = HERE / "results" / f"docker-stats-{run}.txt"
    if not f.exists():
        continue
    cpu, mem = defaultdict(float), {}
    snaps = 0
    for line in f.read_text().splitlines():
        if line.startswith("==="):
            snaps += 1; continue
        m = re.match(r"(\S+)\s+([\d.]+)%\s+(.+?)\s+([\d.]+)%$", line.strip())
        if m and float(m.group(2)) >= cpu[m.group(1)]:
            cpu[m.group(1)] = float(m.group(2)); mem[m.group(1)] = m.group(3)
    top = sorted(cpu, key=lambda x: -cpu[x])[:4]
    print(f"\ndocker stats {run} ({snaps} snapshots): " + "; ".join(f"{n.replace('infrastructure-','').replace('-1','')} {cpu[n]:.0f}% CPU ({mem[n]})" for n in top))
w = HERE / "results" / "watchdog-stress.log"
if w.exists():
    print("\n## Stress watchdog\n\n```\n" + w.read_text() + "```")
