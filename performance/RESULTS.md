# Performance Test Results – Yongdrel Gyenshog (SWE302 Unit 8.1)

Load testing and stress testing of the lottery platform with Apache JMeter, run on 2 December 2026
against the local Docker Compose stack. All numbers below are real measurements from this run.

## 1. Environment

| Item | Value |
|---|---|
| Machine | Apple M4, 10 CPU cores, 16 GB RAM, macOS 26.6.2 |
| Docker | Docker Engine 29.6.2, 10 CPUs and 10.7 GiB memory given to Docker |
| JMeter | Apache JMeter 5.6.3, non-GUI mode, on OpenJDK 17.0.20.1 |
| System under test | Full `infrastructure/compose.yml` stack, 26 containers: API Gateway, 21 microservices, Config Server, MySQL 8.4, RabbitMQ, Redis, Mailpit. Each service container has a 320–448 MiB memory limit. |
| Entry point | API Gateway, `http://localhost:8080`. Every request goes through it. |
| Date | 2 December 2026, 20:21–20:39 (Bhutan time) |

**Note:** JMeter ran on the same laptop as the stack, so the two shared the CPU. The numbers show how
this laptop setup behaves, not a production server.

## 2. What we tested

Each virtual user repeats one student visit. A 0.5–1.5 s random think time comes before each request.

| # | Request | Endpoint | Expected code |
|---|---|---|---|
| 01 | Log in | `POST /api/auth/login` (auth-service) | 200 |
| 02 | List lottery events | `GET /api/events/published` (event-service) | 200 |
| 03 | View one event | `GET /api/events/published/{eventId}` (event-service) | 200 |
| 04 | Ticket availability | `GET /api/ticket-inventory/events/{eventId}/availability` (ticket-inventory-service) | 200 |
| 05 | Reserve a ticket | `POST /api/ticket-inventory/reservations`, with a JWT and a new UUID `idempotencyKey` each time | 201 |

**Test data.** We made the test data with `setup-test-data.sh`:
- one test tenant;
- one ACTIVE test event with 1,000,000 tickets;
- 50 test student accounts, saved in `data/users.csv`.

The users log in for real. The organizer token used to create the event was signed with the local dev
key, the same way the `api-smoke-test.sh` scripts do it.

**Test plan.** `lottery-test-plan.jmx` contains:
- HTTP Request Defaults (localhost:8080);
- an HTTP Header Manager (JSON headers, plus `Authorization: Bearer ${token}` on requests 02–05);
- a CSV Data Set (the user accounts);
- a JSON Extractor (the access token);
- a status-code Response Assertion on every request;
- a Uniform Random Timer;
- one thread group per scenario.

### Pass criteria (our chosen targets)

- **95th percentile response time < 1000 ms**
- **Error rate < 1 %**

### Scenarios

| Scenario | Users | Ramp-up | Duration |
|---|---|---|---|
| 1. Baseline | 1 | – | 2 min |
| 2. Load | 50 | 60 s | 60 s ramp-up + 5 min steady |
| 3. Stress | 50 → 100 → 200 → 400 | 30 s at each step | 2 min per step, 8 min in total |

Stop rule for the stress test: stop raising the load if the error rate is over 5 % for 30 s, or if
the system stops responding.

## 3. Results

Times are in milliseconds. Throughput is requests per second. These numbers are taken from each HTML
report's `statistics.json`.

### Scenario 1 – Baseline (1 user, 2 min)

| Endpoint | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 01 Login | 23 | 123 | 123 | 132 | 146 | 149 | 102 | 149 | 0.00 | 0.20 |
| 02 List lottery events | 23 | 19 | 17 | 31 | 39 | 40 | 10 | 40 | 0.00 | 0.20 |
| 03 View event | 23 | 19 | 16 | 24 | 53 | 60 | 14 | 60 | 0.00 | 0.20 |
| 04 Ticket availability | 22 | 30 | 27 | 44 | 54 | 55 | 18 | 55 | 0.00 | 0.20 |
| 05 Reserve ticket | 22 | 37 | 34 | 50 | 70 | 73 | 24 | 73 | 0.00 | 0.20 |
| **Total** | **113** | **46** | **28** | **123** | **126** | **147** | **10** | **149** | **0.00** | **0.95** |

**Met the pass criteria: YES.** p95 was 126 ms and there were no errors.

### Scenario 2 – Load test (50 users, 60 s ramp-up, 5 min steady)

| Endpoint | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 01 Login | 3236 | 91 | 87 | 98 | 106 | 142 | 80 | 332 | 0.00 | 9.01 |
| 02 List lottery events | 3219 | 4 | 3 | 5 | 7 | 20 | 2 | 77 | 0.00 | 9.00 |
| 03 View event | 3205 | 4 | 3 | 5 | 7 | 18 | 2 | 205 | 0.00 | 8.98 |
| 04 Ticket availability | 3196 | 6 | 5 | 9 | 12 | 31 | 3 | 154 | 0.00 | 9.00 |
| 05 Reserve ticket | 3194 | 10 | 8 | 13 | 16 | 48 | 4 | 241 | 0.00 | 9.02 |
| **Total** | **16050** | **23** | **6** | **87** | **91** | **109** | **2** | **332** | **0.00** | **44.68** |

**Met the pass criteria: YES.** Every endpoint had p95 ≤ 106 ms and there were no errors in 16,050
requests. If we count only the 5-minute steady state after ramp-up, total p95 is 91 ms and throughput
is 48.6 req/s.

The reads (02–04) were faster here than in the baseline. A likely reason is that with steady traffic,
the JVMs and connection pools stay warm.

### Scenario 3 – Stress test (50 → 100 → 200 → 400 users)

Whole run:

| Endpoint | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 01 Login | 14377 | 781 | 139 | 2453 | 3257 | 4654 | 79 | 8213 | 0.00 | 30.03 |
| 02 List lottery events | 14271 | 13 | 6 | 18 | 33 | 184 | 1 | 675 | 0.00 | 29.91 |
| 03 View event | 14211 | 14 | 6 | 19 | 36 | 197 | 2 | 674 | 0.00 | 29.85 |
| 04 Ticket availability | 14132 | 28 | 9 | 35 | 105 | 380 | 2 | 2083 | 0.00 | 29.75 |
| 05 Reserve ticket | 14056 | 43 | 14 | 93 | 158 | 419 | 4 | 1935 | 0.00 | 29.62 |
| **Total** | **71047** | **178** | **18** | **1572** | **2499** | **3914** | **1** | **8213** | **0.00** | **148.39** |

Each step. These numbers come from `results-stress.jtl`, grouped into 2-minute windows:

| Users | Total p95 | Login p95 | Reserve p95 | Error % | Throughput (req/s) | Meets targets? |
|---:|---:|---:|---:|---:|---:|:-:|
| 50 | 89 | 103 | 13 | 0.00 | 43.2 | yes |
| 100 | 90 | 114 | 16 | 0.00 | 91.7 | yes |
| 200 | 131 | 244 | 45 | 0.00 | 181.5 | yes |
| **400** | **2290** | **3943** | **239** | **0.00** | **278.4** | **no** |

**Met the pass criteria: NO.** The whole run had p95 of 2,499 ms. The error rate stayed at 0 %.

#### Where performance broke down

- **Breaking point: between 200 and 400 users.**
  - Up to 200 users, throughput grew in step with the number of users (43 → 92 → 182 req/s) and
    p95 stayed between 89 and 131 ms.
  - At 400 users, throughput rose only to 278 req/s instead of about 360. Total p95 went from
    131 ms to 2,290 ms, more than the 1000 ms target.
  - The stress watchdog log (`stress-watchdog.log`) shows when this happened. The 30-second
    p95 went from 174 ms at 299 active users, to 658 ms at 365 users, to 1,556 ms at 400 users.
- **The first endpoint to fail was `01 Login`.** Its p95 reached 3,943 ms at 400 users, and its
  slowest request took 8.2 s. The other four endpoints stayed under the target: their 400-user p95
  values were 78–239 ms.
- **No errors.** The error rate never went over 5 %; it stayed at 0 %. So the stop rule never fired,
  and the test ran through all four steps. The system slowed down, but every request still succeeded.

## 4. Slowest endpoint and the likely reason

**The slowest endpoint is `01 Login` (auth-service) in every scenario.** Average times were 123 ms in
the baseline, 91 ms in the load test and 781 ms in the stress test.

**Likely reason: password hashing uses a lot of CPU.**
- The Auth Service checks passwords with BCrypt (`BCryptPasswordEncoder`, default strength 10).
  BCrypt is designed to be slow, so that stolen password hashes are hard to crack.
- In `docker-stats-stress.txt`, `auth-service` peaked at **826.6 % CPU**, which is about 8 of the
  10 cores. In the load test it peaked at 166.2 %. No other container went above 120 %
  (the api-gateway peaked at 119.8 %).
- Login times rose exactly when the auth-service used up the CPU.
- MySQL peaked at only 52.2 % CPU, so the database was not the bottleneck.

The reads stayed fast because they are simple primary-key or small-table queries. Reservations stayed
fast too, even though each one locks the event's inventory row.

### Other observations from `docker stats`

- **Memory close to the limits.** Several Java services ran close to their memory limits:
  - ticket-inventory-service: 359.9 MiB of 360 MiB;
  - auth-service: 355.8 of 360 MiB;
  - event-service: 352.5 of 360 MiB.

  None were killed or restarted (`docker inspect`: `OOMKilled=false`, `RestartCount=0`), but there
  is very little memory headroom.
- **No rate limiting on login.** The Gateway has no rate limiter and the Auth Service has no login
  throttling. A flood of login requests can use up the auth-service CPU, as this test showed. This is
  also a brute-force risk.

**Possible improvements:**
- give auth-service more CPU, or run more than one instance;
- add rate limiting on `/api/auth/login`;
- keep users logged in with refresh tokens (`POST /api/auth/refresh`) instead of asking for the
  password again.

## 5. Screenshots (`screenshots/`)

| File | Caption |
|---|---|
| `baseline-1-dashboard-summary.png` | Baseline: APDEX (1.000 for all), Requests Summary (100 % pass), Statistics table |
| `baseline-2-response-times-over-time.png` | Baseline: average response time per endpoint; Login is about 120 ms and the others are under 75 ms |
| `baseline-3-transactions-per-second.png` | Baseline: transactions per second per endpoint (about 0.2/s each) |
| `baseline-4-active-threads-over-time.png` | Baseline: 1 active thread for 2 minutes |
| `load-1-dashboard-summary.png` | Load test: APDEX, Requests Summary (100 % pass), Statistics table for 16,050 requests |
| `load-2-response-times-over-time.png` | Load test: response times stay flat during the 5-minute steady state |
| `load-3-transactions-per-second.png` | Load test: throughput rises during ramp-up, then stays at about 9–10 transactions/s per endpoint |
| `load-4-active-threads-over-time.png` | Load test: 60 s ramp-up to 50 threads, then steady |
| `load-5-terminal-summary.png` | Load test: JMeter console summary (16,050 requests, 44.6/s, 0 errors). Rendered from the saved console output `console-load.txt`; see the note below |
| `stress-1-dashboard-summary.png` | Stress test: APDEX, Requests Summary (100 % pass), Statistics table for 71,047 requests |
| `stress-2-response-times-over-time.png` | Stress test: Login response time jumps above 1 s when the 400-user step starts; the other endpoints stay low |
| `stress-3-transactions-per-second.png` | Stress test: throughput rises with each step, then levels off at 400 users |
| `stress-4-active-threads-over-time.png` | Stress test: active threads step from 50 to 100 to 200 to 400 |

**Note on screenshots:**
- The HTML report screenshots were taken with headless Google Chrome.
- The terminal screenshot shows the real JMeter output saved during the run, drawn in a terminal-style
  window. macOS screen recording permission was not available to take a normal screenshot.
- **The JMeter GUI screenshot of the test plan is not included.** Take it yourself: open
  `lottery-test-plan.jmx` in JMeter, expand the tree, and press Cmd+Shift+4.

## 6. Files

| File | Purpose |
|---|---|
| `lottery-test-plan.jmx` | JMeter test plan, created by `build-test-plan.py` |
| `setup-test-data.sh`, `cleanup-test-data.sh` | Create and remove the test data |
| `run-scenario.sh` | Runs one scenario in non-GUI mode and builds the HTML report |
| `watchdog.py` | Stress-test stop rule (error rate over 5 % or no response) |
| `results-<scenario>.jtl` | Raw JMeter results |
| `report-<scenario>/index.html` | JMeter HTML dashboards |
| `docker-stats-load.txt`, `docker-stats-stress.txt` | Container CPU and memory, taken every 30 s |
| `stress-watchdog.log` | Active users, req/s, error % and p95 every 10 s during the stress test |
| `analyse-results.py`, `analysis.md` | Build the tables in this file from the raw results |

## 7. Cleanup

After the tests, `cleanup-test-data.sh` removed all the test data:
- the test event, its outbox row and its inventory row;
- **17,277 reservations**;
- the test tenant;
- the 50 test users and their identity-map rows.

It then found **0 rows** still matching the test IDs. The test event no longer appears in
`GET /api/events/published`, and the test accounts can no longer log in (HTTP 401). The load generator
stopped at the end of each run, and no JMeter process is left running.

How to repeat the tests:

```sh
cd infrastructure && docker compose up -d
cd ../performance
./setup-test-data.sh
./run-scenario.sh baseline
./run-scenario.sh load
./run-scenario.sh stress
python3 analyse-results.py
./cleanup-test-data.sh
```
