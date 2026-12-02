#!/usr/bin/env python3
"""Turns the JMeter results into the Markdown tables used in RESULTS.md.

  python3 analyse-results.py > analysis.md

* Per-endpoint tables come from report-<scenario>/statistics.json (JMeter's own numbers,
  so they match the HTML dashboards). pct1/pct2/pct3 = 90th/95th/99th percentile.
* Stress steps are computed from results-stress.jtl, bucketed by time since the test started
  (0-120 s = 50 users, 120-240 s = 100, 240-360 s = 200, 360-480 s = 400).
* Container CPU / memory peaks come from docker-stats-<scenario>.txt.
"""
import csv, json, math, re
from collections import defaultdict
from pathlib import Path

HERE = Path(__file__).parent
P95_TARGET, ERR_TARGET = 1000, 1.0
ORDER = ["01 Login", "02 List lottery events", "03 View event", "04 Ticket availability", "05 Reserve ticket", "Total"]


def stats_table(scenario):
    f = HERE / f"report-{scenario}" / "statistics.json"
    if not f.exists():
        return None, f"_No report for {scenario}._\n"
    s = json.loads(f.read_text())
    out = ["| Endpoint | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput (req/s) |",
           "|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|"]
    for k in ORDER:
        if k not in s:
            continue
        r = s[k]
        name = "**Total**" if k == "Total" else k
        out.append(f"| {name} | {r['sampleCount']} | {r['meanResTime']:.0f} | {r['medianResTime']:.0f} | "
                   f"{r['pct1ResTime']:.0f} | {r['pct2ResTime']:.0f} | {r['pct3ResTime']:.0f} | "
                   f"{r['minResTime']:.0f} | {r['maxResTime']:.0f} | {r['errorPct']:.2f} | {r['throughput']:.2f} |")
    return s, "\n".join(out) + "\n"


def verdict(s):
    lines = ["| Endpoint | 95th pct (ms) | p95 < 1000 ms? | Error % | Error < 1%? | Pass? |", "|---|---:|:-:|---:|:-:|:-:|"]
    for k in ORDER:
        if k not in s:
            continue
        r = s[k]
        a, b = r["pct2ResTime"] < P95_TARGET, r["errorPct"] < ERR_TARGET
        lines.append(f"| {'**Total**' if k == 'Total' else k} | {r['pct2ResTime']:.0f} | {'yes' if a else 'no'} | "
                     f"{r['errorPct']:.2f} | {'yes' if b else 'no'} | **{'PASS' if a and b else 'FAIL'}** |")
    return "\n".join(lines) + "\n"


def pct(vals, p):
    # same definition JMeter's report uses (nearest rank)
    v = sorted(vals)
    return v[max(0, math.ceil(p / 100 * len(v)) - 1)] if v else 0


def read_jtl(scenario):
    f = HERE / f"results-{scenario}.jtl"
    rows = list(csv.DictReader(open(f, newline="")))
    t0 = min(int(r["timeStamp"]) for r in rows)
    return rows, t0


def stress_steps():
    rows, t0 = read_jtl("stress")
    steps = [(0, 120, 50), (120, 240, 100), (240, 360, 200), (360, 480, 400)]
    buckets = defaultdict(list)
    for r in rows:
        t = (int(r["timeStamp"]) - t0) / 1000
        for a, b, u in steps:
            if a <= t < b:
                buckets[(u, r["label"])].append(r)
                buckets[(u, "Total")].append(r)
    end = max(int(r["timeStamp"]) + int(r["elapsed"]) for r in rows)
    out = ["| Users | Endpoint | Samples | Avg | 95th | 99th | Max | Error % | Throughput (req/s) |",
           "|---:|---|---:|---:|---:|---:|---:|---:|---:|"]
    summary = []
    for a, b, u in steps:
        dur = min(b, (end - t0) / 1000) - a
        if dur <= 0:
            continue
        for k in ORDER:
            rs = buckets.get((u, k), [])
            if not rs:
                continue
            el = [int(r["elapsed"]) for r in rs]
            err = 100 * sum(r["success"] != "true" for r in rs) / len(rs)
            name = "**Total**" if k == "Total" else k
            out.append(f"| {u} | {name} | {len(rs)} | {sum(el)/len(el):.0f} | {pct(el,95)} | {pct(el,99)} | {max(el)} | "
                       f"{err:.2f} | {len(rs)/dur:.1f} |")
            if k == "Total":
                summary.append((u, pct(el, 95), err, len(rs) / dur))
    return "\n".join(out) + "\n", summary


def errors(scenario):
    rows, _ = read_jtl(scenario)
    c = defaultdict(int)
    for r in rows:
        if r["success"] != "true":
            c[(r["label"], r["responseCode"], (r["failureMessage"] or r["responseMessage"])[:90])] += 1
    if not c:
        return "No failed requests.\n"
    out = ["| Endpoint | Code | Message | Count |", "|---|---|---|---:|"]
    for (l, code, m), n in sorted(c.items(), key=lambda x: -x[1])[:15]:
        out.append(f"| {l} | {code} | {m.replace('|', '/')} | {n} |")
    return "\n".join(out) + "\n"


def load_steady():
    rows, t0 = read_jtl("load")
    by = defaultdict(list)
    for r in rows:
        if (int(r["timeStamp"]) - t0) / 1000 >= 60:
            by[r["label"]].append(r); by["Total"].append(r)
    end = max(int(r["timeStamp"]) for r in rows)
    dur = (end - t0) / 1000 - 60
    out = ["| Endpoint | Samples | Avg | 95th | 99th | Error % | Throughput (req/s) |", "|---|---:|---:|---:|---:|---:|---:|"]
    for k in ORDER:
        rs = by.get(k)
        if not rs:
            continue
        el = [int(r["elapsed"]) for r in rs]
        err = 100 * sum(r["success"] != "true" for r in rs) / len(rs)
        out.append(f"| {'**Total**' if k == 'Total' else k} | {len(rs)} | {sum(el)/len(el):.0f} | {pct(el,95)} | {pct(el,99)} | {err:.2f} | {len(rs)/dur:.1f} |")
    return "\n".join(out) + "\n"


def docker_peaks(scenario, top=8):
    f = HERE / f"docker-stats-{scenario}.txt"
    if not f.exists():
        return "_none_\n"
    cpu, mem, memp, snaps = defaultdict(float), defaultdict(str), defaultdict(float), 0
    for line in f.read_text().splitlines():
        if line.startswith("==="):
            snaps += 1
            continue
        m = re.match(r"(\S+)\s+([\d.]+)%\s+(.+?)\s+([\d.]+)%$", line.strip())
        if not m:
            continue
        n, c, mu, mp = m.group(1), float(m.group(2)), m.group(3), float(m.group(4))
        if c > cpu[n]:
            cpu[n] = c
        if mp > memp[n]:
            memp[n], mem[n] = mp, mu
    out = [f"{snaps} snapshots, 30 s apart. Peak values per container (top {top} by CPU):\n",
           "| Container | Peak CPU % | Peak memory (used / limit) | Peak memory % |", "|---|---:|---|---:|"]
    for n in sorted(cpu, key=lambda x: -cpu[x])[:top]:
        out.append(f"| {n} | {cpu[n]:.1f} | {mem[n]} | {memp[n]:.1f} |")
    return "\n".join(out) + "\n"


if __name__ == "__main__":
    for sc in ["baseline", "load", "stress"]:
        s, t = stats_table(sc)
        print(f"## {sc}\n\n{t}")
        if s:
            print(verdict(s))
            print("Errors:\n\n" + errors(sc))
        if sc == "load" and (HERE / "results-load.jtl").exists():
            print("Steady state only (after the 60 s ramp-up):\n\n" + load_steady())
        if sc != "baseline":
            print(docker_peaks(sc))
    if (HERE / "results-stress.jtl").exists():
        t, summ = stress_steps()
        print("## stress per step\n\n" + t)
        for u, p, e, tp in summ:
            print(f"- {u} users: p95 {p} ms, error {e:.2f}%, {tp:.1f} req/s")
    wd = HERE / "stress-watchdog.log"
    if wd.exists():
        print("\n## watchdog\n\n```\n" + wd.read_text() + "```")
