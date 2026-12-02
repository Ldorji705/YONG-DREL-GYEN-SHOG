## Comparison (JMeter 'Total' row = all HTTP requests; the transaction sample is not included)

| Run | Users | Samples | Avg | Median | 90th | 95th | 99th | Max | Error % | Throughput/s |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Baseline | 5 | 599 | 18 | 15 | 25 | 29 | 120 | 170 | 0.00 | 9.35 |
| Moderate | 20 | 2489 | 21 | 20 | 33 | 36 | 48 | 137 | 0.00 | 35.87 |
| Higher | 50 | 6716 | 18 | 13 | 37 | 46 | 100 | 148 | 0.00 | 84.77 |
| Stress | 100 | 14629 | 10 | 5 | 24 | 40 | 71 | 141 | 0.00 | 163.72 |

## Baseline (5 users) – per request (statistics.json)

| Request | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput/s |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| POST Login | 5 | 118 | 118 | 142 | 142 | 142 | 93 | 142 | 0.00 | 1.23 |
| GET List lottery events | 151 | 12 | 11 | 15 | 18 | 52 | 3 | 72 | 0.00 | 2.38 |
| GET View event | 149 | 13 | 12 | 15 | 16 | 79 | 4 | 130 | 0.00 | 2.37 |
| GET Ticket availability | 148 | 20 | 18 | 23 | 29 | 121 | 7 | 156 | 0.00 | 2.37 |
| POST Reserve ticket | 146 | 26 | 23 | 29 | 33 | 167 | 10 | 170 | 0.00 | 2.38 |
| _Ticket Purchase Workflow (transaction)_ | 148 | 70 | 65 | 79 | 133 | 200 | 42 | 201 | 0.00 | 2.37 |
| **Total (HTTP requests)** | 599 | 18 | 15 | 25 | 29 | 120 | 3 | 170 | 0.00 | 9.35 |

Failures: none

10-second windows (p95 per request, ms; users = active threads):  [nearest-rank p95; may differ from JMeter by a few ms]

| t (s) | users | Login | List | View | Availability | Reserve | errors |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 0–10 | 5 | 142 | 23 | 15 | 72 | 37 | 0 |
| 10–20 | 5 | - | 17 | 14 | 20 | 25 | 0 |
| 20–30 | 5 | - | 15 | 14 | 23 | 27 | 0 |
| 30–40 | 5 | - | 23 | 14 | 79 | 71 | 0 |
| 40–50 | 5 | - | 14 | 27 | 30 | 163 | 0 |
| 50–60 | 5 | - | 14 | 15 | 25 | 30 | 0 |
| 60–70 | 5 | - | 13 | 15 | 23 | 28 | 0 |

## Moderate (20 users) – per request (statistics.json)

| Request | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput/s |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| POST Login | 20 | 113 | 116 | 135 | 137 | 137 | 86 | 137 | 0.00 | 2.09 |
| GET List lottery events | 624 | 13 | 13 | 21 | 23 | 29 | 2 | 34 | 0.00 | 9.08 |
| GET View event | 620 | 17 | 18 | 26 | 28 | 33 | 2 | 34 | 0.00 | 9.09 |
| GET Ticket availability | 615 | 22 | 24 | 31 | 33 | 44 | 4 | 48 | 0.00 | 9.09 |
| POST Reserve ticket | 610 | 28 | 30 | 38 | 40 | 46 | 6 | 53 | 0.00 | 9.08 |
| _Ticket Purchase Workflow (transaction)_ | 615 | 79 | 86 | 104 | 109 | 114 | 18 | 116 | 0.00 | 9.08 |
| **Total (HTTP requests)** | 2489 | 21 | 20 | 33 | 36 | 48 | 2 | 137 | 0.00 | 35.87 |

Failures: none

10-second windows (p95 per request, ms; users = active threads):  [nearest-rank p95; may differ from JMeter by a few ms]

| t (s) | users | Login | List | View | Availability | Reserve | errors |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 0–10 | 20 | 136 | 8 | 11 | 20 | 16 | 0 |
| 10–20 | 20 | - | 19 | 22 | 26 | 32 | 0 |
| 20–30 | 20 | - | 20 | 25 | 33 | 40 | 0 |
| 30–40 | 20 | - | 26 | 29 | 33 | 42 | 0 |
| 40–50 | 20 | - | 25 | 29 | 34 | 41 | 0 |
| 50–60 | 20 | - | 24 | 30 | 46 | 48 | 0 |
| 60–70 | 20 | - | 22 | 29 | 36 | 40 | 0 |

## Higher (50 users) – per request (statistics.json)

| Request | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput/s |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| POST Login | 50 | 99 | 94 | 115 | 134 | 148 | 85 | 148 | 0.00 | 2.55 |
| GET List lottery events | 1684 | 11 | 8 | 20 | 24 | 67 | 2 | 108 | 0.00 | 21.44 |
| GET View event | 1673 | 13 | 11 | 24 | 30 | 79 | 2 | 114 | 0.00 | 21.45 |
| GET Ticket availability | 1661 | 18 | 17 | 32 | 37 | 99 | 3 | 128 | 0.00 | 21.44 |
| POST Reserve ticket | 1648 | 27 | 27 | 46 | 51 | 117 | 5 | 146 | 0.00 | 21.41 |
| _Ticket Purchase Workflow (transaction)_ | 1661 | 69 | 71 | 114 | 147 | 245 | 15 | 277 | 0.00 | 21.42 |
| **Total (HTTP requests)** | 6716 | 18 | 13 | 37 | 46 | 100 | 2 | 148 | 0.00 | 84.77 |

Failures: none

10-second windows (p95 per request, ms; users = active threads):  [nearest-rank p95; may differ from JMeter by a few ms]

| t (s) | users | Login | List | View | Availability | Reserve | errors |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 0–10 | 27 | 142 | 8 | 12 | 14 | 25 | 0 |
| 10–20 | 50 | 95 | 5 | 5 | 8 | 10 | 0 |
| 20–30 | 50 | - | 8 | 8 | 11 | 17 | 0 |
| 30–40 | 50 | - | 23 | 28 | 35 | 47 | 0 |
| 40–50 | 50 | - | 24 | 31 | 35 | 49 | 0 |
| 50–60 | 50 | - | 45 | 37 | 54 | 81 | 0 |
| 60–70 | 50 | - | 81 | 96 | 87 | 115 | 0 |
| 70–80 | 50 | - | 24 | 27 | 36 | 48 | 0 |

## Stress (100 users) – per request (statistics.json)

| Request | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput/s |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| POST Login | 100 | 90 | 87 | 98 | 104 | 141 | 84 | 141 | 0.00 | 3.37 |
| GET List lottery events | 3670 | 5 | 3 | 10 | 17 | 31 | 2 | 64 | 0.00 | 41.39 |
| GET View event | 3645 | 6 | 4 | 15 | 22 | 39 | 1 | 55 | 0.00 | 41.36 |
| GET Ticket availability | 3619 | 10 | 5 | 27 | 37 | 58 | 2 | 81 | 0.00 | 41.31 |
| POST Reserve ticket | 3595 | 16 | 8 | 44 | 54 | 71 | 4 | 97 | 0.00 | 41.27 |
| _Ticket Purchase Workflow (transaction)_ | 3619 | 38 | 22 | 100 | 116 | 139 | 11 | 175 | 0.00 | 41.28 |
| **Total (HTTP requests)** | 14629 | 10 | 5 | 24 | 40 | 71 | 1 | 141 | 0.00 | 163.72 |

Failures: none

10-second windows (p95 per request, ms; users = active threads):  [nearest-rank p95; may differ from JMeter by a few ms]

| t (s) | users | Login | List | View | Availability | Reserve | errors |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 0–10 | 36 | 122 | 8 | 6 | 7 | 11 | 0 |
| 10–20 | 69 | 89 | 4 | 4 | 6 | 8 | 0 |
| 20–30 | 100 | 87 | 4 | 4 | 6 | 8 | 0 |
| 30–40 | 100 | - | 6 | 6 | 9 | 13 | 0 |
| 40–50 | 100 | - | 6 | 6 | 9 | 14 | 0 |
| 50–60 | 100 | - | 8 | 8 | 11 | 19 | 0 |
| 60–70 | 100 | - | 8 | 8 | 12 | 17 | 0 |
| 70–80 | 100 | - | 25 | 29 | 47 | 64 | 0 |
| 80–90 | 100 | - | 33 | 42 | 60 | 74 | 0 |

docker stats baseline (4 snapshots): auth-service 17% CPU (341.1MiB / 360MiB); ticket-inventory-service 7% CPU (357.1MiB / 360MiB); api-gateway 6% CPU (255.1MiB / 448MiB); yongdrel-mysql 5% CPU (763.5MiB / 10.69GiB)

docker stats moderate (5 snapshots): auth-service 30% CPU (341.2MiB / 360MiB); ticket-inventory-service 12% CPU (357.2MiB / 360MiB); api-gateway 12% CPU (255MiB / 448MiB); event-service 11% CPU (355.6MiB / 360MiB)

docker stats higher (5 snapshots): auth-service 29% CPU (341.2MiB / 360MiB); api-gateway 21% CPU (255.5MiB / 448MiB); ticket-inventory-service 19% CPU (357.7MiB / 360MiB); event-service 19% CPU (356.2MiB / 360MiB)

docker stats stress (6 snapshots): auth-service 35% CPU (341.3MiB / 360MiB); api-gateway 34% CPU (255.5MiB / 448MiB); ticket-inventory-service 33% CPU (359.4MiB / 360MiB); event-service 32% CPU (357.6MiB / 360MiB)

## Stress watchdog

```
time_s  users  req/s  error%  p95_ms  note
    14     49   26.9    0.00      87  
    24     82   78.5    0.00      20  
    34    100  153.4    0.00      18  
    44    100  210.2    0.00      19  
    54    100  238.5    0.00      23  
    64    100  243.3    0.00      27  
    74    100  241.7    0.00      32  
    84    100  240.5    0.00      88  
    89    100  239.4    0.00     100  
watchdog finished (JMeter exited)
```
