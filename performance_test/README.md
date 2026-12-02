# JMeter Performance Test – Yongdrel Gyenshog (Lab 6 style)

SWE302 final project. We tested the lottery platform with Apache JMeter, using the same structure as
Lab 6: one test plan, checked first in the GUI and then run without the GUI at four load levels.
All tests ran on 2 December 2026 against the local Docker Compose stack with dummy data.
Every number below is a real measurement.

## 1. Environment

| Item | Value |
|---|---|
| Machine | Apple M4 (10 cores), 16 GB RAM, macOS 26.6.2 |
| Java / JMeter | OpenJDK 17.0.20.1, Apache JMeter 5.6.3 (`screenshots/01-java-jmeter-version.png`) |
| Docker | Docker Engine 29.6.2, with 10 CPUs and 10.7 GiB of memory given to Docker |
| System under test | Full `infrastructure/compose.yml` stack: 27 containers, including the API Gateway, the microservices, MySQL 8.4, RabbitMQ and Redis |
| Target | API Gateway `http://localhost:8080`. Every request goes through it. |
| Test data | Created by `setup_test_data.sh`: 1 test tenant, the event **"Lab6 perf test event"** (ACTIVE, 1,000,000 tickets), and 100 dummy students `lab6-student-001…100@perf-test.local` in `test_data.csv` |

JMeter ran on the same laptop as the stack, so the two shared the CPU.

## 2. Test plan – `Lottery Test Plan.jmx`

```
Lottery Test Plan          User Defined Variables: protocol=http, host=localhost, port=8080, eventName=Lab6 perf test event
├─ HTTP Request Defaults   ${protocol}://${host}:${port}, connect timeout 5000 ms, response timeout 10000 ms
├─ HTTP Header Manager     Content-Type: application/json
├─ Constant Timer          500 ms think time before each request
├─ Thread Group: students  (1 user, 1 loop in the saved file)
│  ├─ Once Only Controller
│  │  └─ POST Login                  /api/auth/login
│  │     ├─ CSV Data Set Config      test_data.csv: email,password; ignore first line; no recycle; stop thread on EOF; all threads
│  │     ├─ JSON Extractor           token = $.accessToken (default NOT_FOUND)
│  │     └─ Response Assertion       code = 200
│  └─ Ticket Purchase Workflow       (Transaction Controller, "Generate parent sample" off, so each request is kept)
│     ├─ HTTP Header Manager         Authorization: Bearer ${token}
│     ├─ Duration Assertion          1000 ms
│     ├─ GET List lottery events     /api/events/published
│     │     JSON Extractor eventId = $[?(@.title == '${eventName}')].id (default NOT_FOUND)
│     ├─ GET View event              /api/events/published/${eventId}
│     ├─ GET Ticket availability     /api/ticket-inventory/events/${eventId}/availability
│     └─ POST Reserve ticket         /api/ticket-inventory/reservations
│           User Parameters idemKey = ${__UUID()}; header Idempotency-Key: ${idemKey}
│           body {"eventId":"${eventId}","quantity":1,"idempotencyKey":"${idemKey}"}
├─ View Results Tree      (turned off for the load runs)
└─ Summary Report
```

### Assertions

| Request | Assertion | Expected |
|---|---|---|
| POST Login | Response code | 200 |
| GET List lottery events | Response code, and the body contains the event name | 200, contains `${eventName}` |
| GET View event | Response code, and the body contains the event ID | 200, contains `${eventId}` |
| GET Ticket availability | Response code, and the body contains the word "available" | 200, contains `available` |
| POST Reserve ticket | Response code, and the body contains "RESERVED" | **201 Created**, contains `RESERVED` |
| All 4 workflow requests | Duration Assertion | each request answers in under 1000 ms |

### Scenarios

Each load run is one command in non-GUI mode: `./run_load_test.sh <name> <users> <ramp-up> <steady>`.

For each run, `prepare_run_plan.py` makes a copy of the saved plan with that run's users, ramp-up and
duration, endless loops with the scheduler on, and View Results Tree turned off.

Each run writes its own fresh `results/<run>.jtl` and HTML report `reports/<run>/`. It also saves
`docker stats` every 15 s to `results/docker-stats-<run>.txt`.

| Run | Users | Ramp-up | Time after ramp-up | Loops | Stop rule |
|---|---:|---:|---:|---|---|
| Validation (GUI and non-GUI) | 1 | 1 s | – | 1 | – |
| Baseline | 5 | 5 s | 60 s | infinite + scheduler | – |
| Moderate | 20 | 10 s | 60 s | infinite + scheduler | – |
| Higher | 50 | 20 s | 60 s | infinite + scheduler | – |
| Stress | 100 | 30 s | 60 s | infinite + scheduler | stop if errors > 5 % over 30 s (`../performance/watchdog.py`) |

## 3. Debugging

We first built the plan exactly as the design said, then ran it with 1 user, then with 20 users.
These are the real problems we found and how we fixed them. All fixes are in the test plan or the
test data; we did not change any application code.

| # | What happened | Cause | Fix |
|---|---|---|---|
| 1 | **Validation attempt 1: all 6 samples failed with HTTP 401, including POST Login** (`results/validation-attempt1.jtl`) | The plan-wide Header Manager sent `Authorization: Bearer ${token}` on every request. Before login, `${token}` does not exist yet, so JMeter sent the literal text `Bearer ${token}`. The API Gateway rejects any invalid bearer token, even on public routes such as `/api/auth/login`. | The plan-wide Header Manager keeps only `Content-Type`. `Authorization` moved to a Header Manager inside "Ticket Purchase Workflow", which runs after login. **Attempt 2: 6/6 passed.** |
| 2 | **Reserve failed with HTTP 409** when the eventId extractor took the first event, `$[0].id` (`debugging/v2-validation.jtl`) | The first event in the list was "119th National Day", which is **COMPLETED**. View and availability still returned 200, but reserving gave 409 "Event is not open for sales". The API also does not promise any order for this list. | The extractor picks the test event by name: `$[?(@.title == '${eventName}')].id` |
| 3 | **With 20 users for 30 s, the run stopped after 4.4 s.** Only 10 users ran and only 10 tickets were reserved, yet JMeter reported **0 errors** (`results/check-csv-at-tg.jtl`) | The CSV Data Set was at Thread Group level, so every loop read a new line. With 10 lines, Recycle on EOF = False and Stop thread on EOF = True, all users stopped once the 10 lines were used. This failure is silent. | The CSV Data Set moved under POST Login (inside the Once Only Controller), so each user reads one line. `test_data.csv` grew to **100 accounts**, one per user in the largest run. Recheck: 20 users ran the full 30 s, 1,306 samples, 0 errors (`results/check-csv-at-login.jtl`). |
| 4 | **The first Baseline run did not stop.** It was still running after 9.5 minutes instead of 65 s. | When "Specify thread lifetime" is unticked, the JMeter GUI does not save the scheduler and duration settings at all. Our copy script only changed settings that already existed in the file, so the run had endless loops and no time limit. | `prepare_run_plan.py` now adds missing settings and checks the copy before starting. The run was stopped, its results were deleted, and all four runs were done again. |

We also ran a **deliberate assertion failure** in the GUI, as in Lab 6: we changed the expected code
for POST Reserve ticket from 201 to 200 and ran the test. The request turned red with "Expected HTTP 200".
We then set it back to 201. See screenshot 15.

## 4. Results

### Comparison of the four runs

These figures come from the "Total" row of each HTML report. Total covers all HTTP requests. JMeter
leaves out the "Ticket Purchase Workflow" transaction sample, because it would count the same requests
twice. Times are in ms.

| Run | Users | Samples | Avg | Median | 90th | 95th | 99th | Max | Error % | Throughput/s |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Baseline | 5 | 599 | 18 | 15 | 25 | 29 | 120 | 170 | 0.00 | 9.35 |
| Moderate | 20 | 2489 | 21 | 20 | 33 | 36 | 48 | 137 | 0.00 | 35.87 |
| Higher | 50 | 6716 | 18 | 13 | 37 | 46 | 100 | 148 | 0.00 | 84.77 |
| Stress | 100 | 14629 | 10 | 5 | 24 | 40 | 71 | 141 | 0.00 | 163.72 |

- **No errors in any run.** No assertion failed, so no request took longer than 1000 ms.
- The stress test's 5 % error stop rule never fired.

### Per-request results

Taken from `reports/<run>/statistics.json`. Times are in ms.

**Baseline – 5 users**

| Request | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput/s |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| POST Login | 5 | 118 | 118 | 142 | 142 | 142 | 93 | 142 | 0.00 | 1.23 |
| GET List lottery events | 151 | 12 | 11 | 15 | 18 | 52 | 3 | 72 | 0.00 | 2.38 |
| GET View event | 149 | 13 | 12 | 15 | 16 | 79 | 4 | 130 | 0.00 | 2.37 |
| GET Ticket availability | 148 | 20 | 18 | 23 | 29 | 121 | 7 | 156 | 0.00 | 2.37 |
| POST Reserve ticket | 146 | 26 | 23 | 29 | 33 | 167 | 10 | 170 | 0.00 | 2.38 |
| _Ticket Purchase Workflow (transaction)_ | 148 | 70 | 65 | 79 | 133 | 200 | 42 | 201 | 0.00 | 2.37 |

**Moderate – 20 users**

| Request | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput/s |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| POST Login | 20 | 113 | 116 | 135 | 137 | 137 | 86 | 137 | 0.00 | 2.09 |
| GET List lottery events | 624 | 13 | 13 | 21 | 23 | 29 | 2 | 34 | 0.00 | 9.08 |
| GET View event | 620 | 17 | 18 | 26 | 28 | 33 | 2 | 34 | 0.00 | 9.09 |
| GET Ticket availability | 615 | 22 | 24 | 31 | 33 | 44 | 4 | 48 | 0.00 | 9.09 |
| POST Reserve ticket | 610 | 28 | 30 | 38 | 40 | 46 | 6 | 53 | 0.00 | 9.08 |
| _Ticket Purchase Workflow (transaction)_ | 615 | 79 | 86 | 104 | 109 | 114 | 18 | 116 | 0.00 | 9.08 |

**Higher – 50 users**

| Request | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput/s |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| POST Login | 50 | 99 | 94 | 115 | 134 | 148 | 85 | 148 | 0.00 | 2.55 |
| GET List lottery events | 1684 | 11 | 8 | 20 | 24 | 67 | 2 | 108 | 0.00 | 21.44 |
| GET View event | 1673 | 13 | 11 | 24 | 30 | 79 | 2 | 114 | 0.00 | 21.45 |
| GET Ticket availability | 1661 | 18 | 17 | 32 | 37 | 99 | 3 | 128 | 0.00 | 21.44 |
| POST Reserve ticket | 1648 | 27 | 27 | 46 | 51 | 117 | 5 | 146 | 0.00 | 21.41 |
| _Ticket Purchase Workflow (transaction)_ | 1661 | 69 | 71 | 114 | 147 | 245 | 15 | 277 | 0.00 | 21.42 |

**Stress – 100 users**

| Request | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput/s |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| POST Login | 100 | 90 | 87 | 98 | 104 | 141 | 84 | 141 | 0.00 | 3.37 |
| GET List lottery events | 3670 | 5 | 3 | 10 | 17 | 31 | 2 | 64 | 0.00 | 41.39 |
| GET View event | 3645 | 6 | 4 | 15 | 22 | 39 | 1 | 55 | 0.00 | 41.36 |
| GET Ticket availability | 3619 | 10 | 5 | 27 | 37 | 58 | 2 | 81 | 0.00 | 41.31 |
| POST Reserve ticket | 3595 | 16 | 8 | 44 | 54 | 71 | 4 | 97 | 0.00 | 41.27 |
| _Ticket Purchase Workflow (transaction)_ | 3619 | 38 | 22 | 100 | 116 | 139 | 11 | 175 | 0.00 | 41.28 |

### Which request was slowest, and when did it get worse?

**POST Login is the slowest request.** Its average was 90–118 ms in every run.
- **Likely reason:** the Auth Service checks passwords with BCrypt, which is made to be slow.
- In this plan each user logs in only once (Once Only Controller), so login had little effect on the
  total load.

**POST Reserve ticket is the slowest request that runs every loop,** and it slowed down the most as
users were added. Its 95th percentile went from 33 ms at 5 users, to 40 ms at 20, 51 ms at 50 and
54 ms at 100. Ticket availability followed the same pattern: 29 → 33 → 37 → 37 ms.

**At what load did things get worse?** Not before 100 users. Every run passed with 0 errors, and no
request came near 1000 ms: the highest 95th percentile for a single request was 54 ms.
- **Throughput grew in step with users:** 9.4 → 35.9 → 84.8 → 163.7 requests per second.
- **The first sign of strain was at the end of the stress run.** In the last 20 seconds at 100 users,
  the 30-second 95th percentile from the watchdog rose from about 20–30 ms to 88–100 ms.
  The 10-second windows show POST Reserve ticket p95 at 64–74 ms, compared with 8–19 ms earlier in
  the same run (`results/analysis.md`).
- The stress run's averages (10 ms) were lower than the moderate run's (21 ms). The services had
  warmed up after three earlier runs, and the stress run had more fast GETs per second. These are real
  measurements, so they are reported as they are.

**Containers (`docker stats`):**
- Auth Service: at most 35 % CPU. Ticket inventory, event service and API Gateway: up to 33 %, 32 %
  and 34 % CPU.
- **Memory was near the limit:**
  - ticket-inventory-service used up to 359.4 MiB of its 360 MiB limit;
  - event-service used up to 357.6 MiB;
  - auth-service used up to 341.3 MiB.
- No container restarted.

**Compared with the earlier test in `../performance/`:** that plan logged in on **every** loop, and
login p95 broke above 1000 ms between 200 and 400 users. With login only once per user (this plan),
the system handled 100 users easily.

## 5. Screenshots (`screenshots/`)

| File | What it shows | Made by |
|---|---|---|
| `01-java-jmeter-version.png` | `java -version` and `jmeter --version` | Claude (real terminal output, drawn as an image) |
| `01-about.png` | JMeter Help → About | **You, in the GUI** |
| `02`–`15` | Test plan tree, each element's settings, validation run (all green), real event ID, Summary Report, deliberate failure | **You, in the GUI** (see the checklist from Claude) |
| `16-baseline-statistics.png` | Baseline – Statistics table | Claude (headless Chrome) |
| `17-moderate-statistics.png` | Moderate – Statistics table | Claude |
| `18-higher-statistics.png` | Higher – Statistics table | Claude |
| `19-stress-statistics.png` | Stress – Statistics table | Claude |
| `20-baseline-response-times-over-time.png` | Baseline – Response Times Over Time | Claude |
| `21-baseline-transactions-per-second.png` | Baseline – Transactions Per Second | Claude |
| `22-moderate-response-times-over-time.png` | Moderate – Response Times Over Time | Claude |
| `23-moderate-transactions-per-second.png` | Moderate – Transactions Per Second | Claude |
| `24-higher-response-times-over-time.png` | Higher – Response Times Over Time | Claude |
| `25-higher-transactions-per-second.png` | Higher – Transactions Per Second | Claude |
| `26-stress-response-times-over-time.png` | Stress – Response Times Over Time | Claude |
| `27-stress-transactions-per-second.png` | Stress – Transactions Per Second | Claude |

## 6. Files

| File | Purpose |
|---|---|
| `Lottery Test Plan.jmx` | The test plan, saved by you in the GUI (backup: `Lottery Test Plan.backup.jmx`) |
| `Lottery Test Plan - reference.jmx`, `build_test_plan.py` | A generated reference copy of the same plan |
| `debugging/` | The plans and results that reproduce problems 1 and 2 |
| `setup_test_data.sh`, `cleanup_test_data.sh`, `test_data.csv`, `test_data.env` | Dummy data |
| `validate.sh` | 1-user validation run, without the GUI |
| `run_load_test.sh`, `prepare_run_plan.py` | Load runs |
| `results/` | `.jtl` results, console output, JMeter logs, docker stats, `analysis.md` |
| `reports/<run>/index.html` | JMeter HTML dashboards |
| `analyse_results.py`, `screenshot_reports.js` | Build the tables and the report screenshots |

How to repeat the tests:

```sh
cd infrastructure && docker compose up -d && cd ../performance_test
./setup_test_data.sh
./validate.sh check
./run_load_test.sh baseline 5 5 60
./run_load_test.sh moderate 20 10 60
./run_load_test.sh higher 50 20 60
./run_load_test.sh stress 100 30 60
python3 analyse_results.py > results/analysis.md
./cleanup_test_data.sh   # removes the dummy event, reservations, orders and accounts
```
