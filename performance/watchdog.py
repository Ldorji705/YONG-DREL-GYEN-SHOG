#!/usr/bin/env python3
"""Stress-test watchdog. Follows a JMeter CSV .jtl while the test runs.

Every 10 s it logs the last 30 s: active users, requests/s, error %, p95.
It stops the test (JMeter shutdown.sh = graceful stop) when either
  * the error rate over the last 30 s is above 5 % (with at least 50 samples), or
  * no sample has finished for 30 s while the test is running (system not responding).

usage: watchdog.py <results.jtl> <log file> <jmeter bin dir> <jmeter pid>
"""
import csv, os, subprocess, sys, time

jtl, log_path, jmeter_bin, pid = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4])
WINDOW_MS, LIMIT, MIN_SAMPLES = 30_000, 5.0, 50

def alive(p):
    try:
        os.kill(p, 0); return True
    except OSError:
        return False

rows, header, pos, start, last_new = [], None, 0, None, time.time()
log = open(log_path, "a", buffering=1)
log.write("time_s  users  req/s  error%  p95_ms  note\n")
stopped = False
while alive(pid):
    time.sleep(10)
    if not os.path.exists(jtl):
        continue
    with open(jtl, newline="") as f:
        f.seek(pos)
        chunk = f.read()
        # only consume complete lines
        cut = chunk.rfind("\n") + 1
        pos += len(chunk[:cut].encode())
    lines = chunk[:cut].splitlines()
    if header is None and lines:
        header, lines = lines[0].split(","), lines[1:]
    new = []
    for r in csv.reader(lines):
        if len(r) < len(header):
            continue
        d = dict(zip(header, r))
        try:
            new.append((int(d["timeStamp"]) + int(d["elapsed"]), int(d["elapsed"]), d["success"] == "true", int(d["allThreads"])))
        except (ValueError, KeyError):
            continue
    if new:
        last_new = time.time()
        rows.extend(new)
        if start is None:
            start = min(r[0] - r[1] for r in new)
    if start is None:
        continue
    now_ms = max(r[0] for r in rows)
    win = [r for r in rows if r[0] >= now_ms - WINDOW_MS]
    rows = win  # keep memory small
    n = len(win)
    err = 100.0 * sum(1 for r in win if not r[2]) / n if n else 0.0
    p95 = sorted(r[1] for r in win)[int(0.95 * (n - 1))] if n else 0
    users = max(r[3] for r in win) if n else 0
    t = (now_ms - start) / 1000
    note = ""
    if n >= MIN_SAMPLES and err > LIMIT:
        note = f"STOP: error rate {err:.1f}% > {LIMIT}% over last 30 s at {users} users"
    elif time.time() - last_new > 30:
        note = f"STOP: no response for {time.time() - last_new:.0f} s at {users} users"
    log.write(f"{t:6.0f}  {users:5d}  {n / (WINDOW_MS / 1000):5.1f}  {err:6.2f}  {p95:6d}  {note}\n")
    if note and not stopped:
        stopped = True
        subprocess.run([os.path.join(jmeter_bin, "shutdown.sh")], capture_output=True)
log.write("watchdog finished (JMeter exited)\n")
