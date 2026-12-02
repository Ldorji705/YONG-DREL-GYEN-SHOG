## baseline

| Endpoint | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput (req/s) |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 01 Login | 23 | 123 | 123 | 132 | 146 | 149 | 102 | 149 | 0.00 | 0.20 |
| 02 List lottery events | 23 | 19 | 17 | 31 | 39 | 40 | 10 | 40 | 0.00 | 0.20 |
| 03 View event | 23 | 19 | 16 | 24 | 53 | 60 | 14 | 60 | 0.00 | 0.20 |
| 04 Ticket availability | 22 | 30 | 27 | 44 | 54 | 55 | 18 | 55 | 0.00 | 0.20 |
| 05 Reserve ticket | 22 | 37 | 34 | 50 | 70 | 73 | 24 | 73 | 0.00 | 0.20 |
| **Total** | 113 | 46 | 28 | 123 | 126 | 147 | 10 | 149 | 0.00 | 0.95 |

| Endpoint | 95th pct (ms) | p95 < 1000 ms? | Error % | Error < 1%? | Pass? |
|---|---:|:-:|---:|:-:|:-:|
| 01 Login | 146 | yes | 0.00 | yes | **PASS** |
| 02 List lottery events | 39 | yes | 0.00 | yes | **PASS** |
| 03 View event | 53 | yes | 0.00 | yes | **PASS** |
| 04 Ticket availability | 54 | yes | 0.00 | yes | **PASS** |
| 05 Reserve ticket | 70 | yes | 0.00 | yes | **PASS** |
| **Total** | 126 | yes | 0.00 | yes | **PASS** |

Errors:

No failed requests.

## load

| Endpoint | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput (req/s) |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 01 Login | 3236 | 91 | 87 | 98 | 106 | 142 | 80 | 332 | 0.00 | 9.01 |
| 02 List lottery events | 3219 | 4 | 3 | 5 | 7 | 20 | 2 | 77 | 0.00 | 9.00 |
| 03 View event | 3205 | 4 | 3 | 5 | 7 | 18 | 2 | 205 | 0.00 | 8.98 |
| 04 Ticket availability | 3196 | 6 | 5 | 9 | 12 | 31 | 3 | 154 | 0.00 | 9.00 |
| 05 Reserve ticket | 3194 | 10 | 8 | 13 | 16 | 48 | 4 | 241 | 0.00 | 9.02 |
| **Total** | 16050 | 23 | 6 | 87 | 91 | 109 | 2 | 332 | 0.00 | 44.68 |

| Endpoint | 95th pct (ms) | p95 < 1000 ms? | Error % | Error < 1%? | Pass? |
|---|---:|:-:|---:|:-:|:-:|
| 01 Login | 106 | yes | 0.00 | yes | **PASS** |
| 02 List lottery events | 7 | yes | 0.00 | yes | **PASS** |
| 03 View event | 7 | yes | 0.00 | yes | **PASS** |
| 04 Ticket availability | 12 | yes | 0.00 | yes | **PASS** |
| 05 Reserve ticket | 16 | yes | 0.00 | yes | **PASS** |
| **Total** | 91 | yes | 0.00 | yes | **PASS** |

Errors:

No failed requests.

Steady state only (after the 60 s ramp-up):

| Endpoint | Samples | Avg | 95th | 99th | Error % | Throughput (req/s) |
|---|---:|---:|---:|---:|---:|---:|
| 01 Login | 2914 | 90 | 102 | 141 | 0.00 | 9.7 |
| 02 List lottery events | 2909 | 4 | 6 | 18 | 0.00 | 9.7 |
| 03 View event | 2903 | 4 | 7 | 15 | 0.00 | 9.7 |
| 04 Ticket availability | 2902 | 6 | 11 | 26 | 0.00 | 9.7 |
| 05 Reserve ticket | 2909 | 9 | 15 | 45 | 0.00 | 9.7 |
| **Total** | 14537 | 23 | 91 | 104 | 0.00 | 48.6 |

12 snapshots, 30 s apart. Peak values per container (top 8 by CPU):

| Container | Peak CPU % | Peak memory (used / limit) | Peak memory % |
|---|---:|---|---:|
| infrastructure-auth-service-1 | 166.2 | 296.5MiB / 360MiB | 82.4 |
| infrastructure-ticket-inventory-service-1 | 27.0 | 359.8MiB / 360MiB | 99.9 |
| infrastructure-api-gateway-1 | 23.0 | 221.5MiB / 448MiB | 49.4 |
| yongdrel-mysql | 14.4 | 730.6MiB / 10.69GiB | 6.7 |
| infrastructure-mailpit-1 | 9.7 | 71.75MiB / 10.69GiB | 0.7 |
| infrastructure-wallet-service-1 | 7.7 | 315.3MiB / 320MiB | 98.5 |
| infrastructure-event-service-1 | 7.4 | 345.7MiB / 360MiB | 96.0 |
| yongdrel-rabbitmq | 6.3 | 172.6MiB / 10.69GiB | 1.6 |

## stress

| Endpoint | Samples | Avg | Median | 90th | 95th | 99th | Min | Max | Error % | Throughput (req/s) |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 01 Login | 14377 | 781 | 139 | 2453 | 3257 | 4654 | 79 | 8213 | 0.00 | 30.03 |
| 02 List lottery events | 14271 | 13 | 6 | 18 | 33 | 184 | 1 | 675 | 0.00 | 29.91 |
| 03 View event | 14211 | 14 | 6 | 19 | 36 | 197 | 2 | 674 | 0.00 | 29.85 |
| 04 Ticket availability | 14132 | 28 | 9 | 35 | 105 | 380 | 2 | 2083 | 0.00 | 29.75 |
| 05 Reserve ticket | 14056 | 43 | 14 | 93 | 158 | 419 | 4 | 1935 | 0.00 | 29.62 |
| **Total** | 71047 | 178 | 18 | 1572 | 2499 | 3914 | 1 | 8213 | 0.00 | 148.39 |

| Endpoint | 95th pct (ms) | p95 < 1000 ms? | Error % | Error < 1%? | Pass? |
|---|---:|:-:|---:|:-:|:-:|
| 01 Login | 3257 | no | 0.00 | yes | **FAIL** |
| 02 List lottery events | 33 | yes | 0.00 | yes | **PASS** |
| 03 View event | 36 | yes | 0.00 | yes | **PASS** |
| 04 Ticket availability | 105 | yes | 0.00 | yes | **PASS** |
| 05 Reserve ticket | 158 | yes | 0.00 | yes | **PASS** |
| **Total** | 2499 | no | 0.00 | yes | **FAIL** |

Errors:

No failed requests.

15 snapshots, 30 s apart. Peak values per container (top 8 by CPU):

| Container | Peak CPU % | Peak memory (used / limit) | Peak memory % |
|---|---:|---|---:|
| infrastructure-auth-service-1 | 826.6 | 355.8MiB / 360MiB | 98.8 |
| infrastructure-api-gateway-1 | 119.8 | 258.5MiB / 448MiB | 57.7 |
| infrastructure-ticket-inventory-service-1 | 77.8 | 359.9MiB / 360MiB | 100.0 |
| infrastructure-event-service-1 | 56.0 | 352.5MiB / 360MiB | 97.9 |
| yongdrel-mysql | 52.2 | 739.3MiB / 10.69GiB | 6.8 |
| infrastructure-winner-service-1 | 6.5 | 293.9MiB / 360MiB | 81.6 |
| infrastructure-service-template-1 | 4.7 | 362.7MiB / 10.69GiB | 3.3 |
| infrastructure-reporting-service-1 | 3.7 | 288.2MiB / 320MiB | 90.1 |

## stress per step

| Users | Endpoint | Samples | Avg | 95th | 99th | Max | Error % | Throughput (req/s) |
|---:|---|---:|---:|---:|---:|---:|---:|---:|
| 50 | 01 Login | 1062 | 89 | 103 | 129 | 227 | 0.00 | 8.8 |
| 50 | 02 List lottery events | 1046 | 4 | 7 | 15 | 99 | 0.00 | 8.7 |
| 50 | 03 View event | 1036 | 4 | 7 | 15 | 84 | 0.00 | 8.6 |
| 50 | 04 Ticket availability | 1028 | 6 | 10 | 20 | 52 | 0.00 | 8.6 |
| 50 | 05 Reserve ticket | 1017 | 9 | 13 | 33 | 144 | 0.00 | 8.5 |
| 50 | **Total** | 5189 | 23 | 89 | 104 | 227 | 0.00 | 43.2 |
| 100 | 01 Login | 2221 | 95 | 114 | 264 | 483 | 0.00 | 18.5 |
| 100 | 02 List lottery events | 2211 | 4 | 7 | 35 | 256 | 0.00 | 18.4 |
| 100 | 03 View event | 2200 | 5 | 7 | 53 | 169 | 0.00 | 18.3 |
| 100 | 04 Ticket availability | 2191 | 7 | 12 | 67 | 315 | 0.00 | 18.3 |
| 100 | 05 Reserve ticket | 2181 | 10 | 16 | 89 | 265 | 0.00 | 18.2 |
| 100 | **Total** | 11004 | 24 | 90 | 149 | 483 | 0.00 | 91.7 |
| 200 | 01 Login | 4399 | 130 | 244 | 697 | 1629 | 0.00 | 36.7 |
| 200 | 02 List lottery events | 4373 | 9 | 17 | 129 | 549 | 0.00 | 36.4 |
| 200 | 03 View event | 4357 | 9 | 16 | 114 | 527 | 0.00 | 36.3 |
| 200 | 04 Ticket availability | 4334 | 13 | 23 | 189 | 615 | 0.00 | 36.1 |
| 200 | 05 Reserve ticket | 4318 | 21 | 45 | 244 | 798 | 0.00 | 36.0 |
| 200 | **Total** | 21781 | 37 | 131 | 320 | 1629 | 0.00 | 181.5 |
| 400 | 01 Login | 6695 | 1546 | 3943 | 5310 | 8213 | 0.00 | 56.4 |
| 400 | 02 List lottery events | 6641 | 20 | 78 | 220 | 675 | 0.00 | 55.9 |
| 400 | 03 View event | 6618 | 21 | 79 | 238 | 674 | 0.00 | 55.7 |
| 400 | 04 Ticket availability | 6579 | 49 | 185 | 860 | 2083 | 0.00 | 55.4 |
| 400 | 05 Reserve ticket | 6540 | 75 | 239 | 654 | 1935 | 0.00 | 55.1 |
| 400 | **Total** | 33073 | 346 | 2290 | 3958 | 8213 | 0.00 | 278.4 |

- 50 users: p95 89 ms, error 0.00%, 43.2 req/s
- 100 users: p95 90 ms, error 0.00%, 91.7 req/s
- 200 users: p95 131 ms, error 0.00%, 181.5 req/s
- 400 users: p95 2290 ms, error 0.00%, 278.4 req/s

## watchdog

```
time_s  users  req/s  error%  p95_ms  note
    12     23    4.6    0.00     116  
    23     41   15.4    0.00     101  
    32     50   30.3    0.00      95  
    43     50   42.1    0.00      91  
    52     50   47.9    0.00      90  
    63     50   48.3    0.00      89  
    73     50   48.8    0.00      89  
    82     50   48.7    0.00      88  
    92     50   48.9    0.00      89  
   103     50   48.4    0.00      89  
   112     50   48.8    0.00      88  
   122     57   49.0    0.00      88  
   132     73   54.2    0.00      88  
   143     91   64.1    0.00      88  
   153    100   78.8    0.00      87  
   163    100   90.3    0.00      87  
   173    100   96.0    0.00      88  
   183    100   97.5    0.00      88  
   193    100   97.5    0.00      88  
   203    100   96.8    0.00      91  
   213    100   96.5    0.00     105  
   223    100   97.0    0.00     113  
   233    100   97.8    0.00     102  
   243    115   98.6    0.00      89  
   253    149  108.4    0.00      89  
   263    183  126.7    0.00     106  
   273    200  156.9    0.00     113  
   283    200  179.6    0.00     118  
   293    200  193.0    0.00     114  
   303    200  193.9    0.00     119  
   313    200  193.4    0.00     125  
   323    200  190.8    0.00     164  
   333    200  191.1    0.00     170  
   343    200  189.9    0.00     185  
   353    200  191.7    0.00     136  
   363    231  194.5    0.00     131  
   373    299  212.5    0.00     174  
   383    365  236.9    0.00     658  
   393    400  259.2    0.00    1556  
   403    400  263.5    0.00    2064  
   413    400  268.4    0.00    2768  
   423    400  280.6    0.00    2738  
   433    400  282.6    0.00    2840  
   443    400  281.1    0.00    2800  
   453    400  285.4    0.00    2702  
   463    400  301.9    0.00    2213  
   473    400  301.9    0.00    2073  
   479    400  301.1    0.00    2022  
watchdog finished (JMeter exited)
```
