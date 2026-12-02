# Cypress GUI Test Results – Yongdrel Gyenshog (SWE302 Unit 7.5 / Practical 8)

End-to-end GUI tests of the Next.js front end, written with Cypress. They ran on 2 December 2026
against the local Docker Compose stack and the dev server (`npm run dev`, http://localhost:3000),
using the same dummy accounts and test event as the JMeter test.
All numbers below are real.

## Setup

| Item | Value |
|---|---|
| Cypress | **16.3.0**, dev dependency. Headless runs use the built-in Electron browser. We first installed 13.17.0, but its interactive window stayed white on macOS 26 ("Terminating renderer for bad IPC message, reason 114"), so we upgraded. Runs 1–2 used 13.17.0, run 3 used 16.3.0. |
| Config | `cypress.config.js`: `baseUrl` `http://localhost:3000` (must match `APP_ORIGIN`, or the login route rejects the request), viewport 1280×800 |
| Run commands | `npm run cy:run` (headless) and `npm run cy:open` (GUI). Both clear `ELECTRON_RUN_AS_NODE`. VS Code's terminal sets that variable, and it stops Cypress from starting ("bad option: --no-sandbox"). |
| Element locators | `cy.get('[data-cy=...]')` only. We added 23 `data-cy` attributes to 8 components. Only markup changed, no logic. |
| Custom command | `cy.login(email, password)` in `cypress/support/commands.js` logs in through the real form. `cy.session()` caches the login. |
| Fixture | `cypress/fixtures/testData.json` holds the dummy accounts, the test event and the expected messages. |
| Test data | Accounts `lab6-student-001` and `-002@perf-test.local`, event "Lab6 perf test event", and the 3 COMPLETED draws already in the local stack |

## Results

We ran the suite three times, and all three runs passed. The table shows the **final run**, on
Cypress 16.3.0 (`cypress/results/run-3-cypress16-output.txt`).

| Spec | Tests | Passed | Failed | Duration |
|---|---:|---:|---:|---:|
| access-control.cy.js | 3 | 3 | 0 | 00:09 |
| draw-verification.cy.js | 2 | 2 | 0 | 00:03 |
| events.cy.js | 2 | 2 | 0 | 00:04 |
| login.cy.js | 3 | 3 | 0 | 00:07 |
| reserve-ticket.cy.js | 1 | 1 | 0 | 00:02 |
| **Total** | **11** | **11** | **0** | **00:27** |

Earlier runs on Cypress 13.17.0 also passed 11/11: `run-1-output.txt` took 00:39 and
`run-2-output.txt` took 00:33.

### Tests

| Spec | Test | What it checks |
|---|---|---|
| login | logs in with valid details and opens the student dashboard | URL `/student/dashboard`, title "Welcome to your dashboard" |
| login | shows an error and stays on the login page when the password is wrong | Message "Invalid email or password.", still on `/login` |
| login | shows validation messages when email and password are empty | "Enter a valid email address." and "Enter your password." |
| events | lists the test event on the lotteries page | Searching shows exactly 1 card, "Lab6 perf test event" |
| events | opens the test event and shows its details and ticket availability | Title, price "BTN 10.00", availability "N of 1000000", Reserve button enabled |
| reserve-ticket | reserves a ticket and shows the order confirmation | "Order AWAITING_PAYMENT · Hold expires …" and a link to `/student/orders/<id>` |
| access-control | sends a logged-out user to the login page, remembering where they wanted to go | `/student/dashboard` goes to `/login?returnTo=%2Fstudent%2Fdashboard` |
| access-control | does not let a student open an organizer page | `/organizer/events` goes to `/student/dashboard?organizerAccess=required` and shows the notice |
| access-control | does not let a student open an admin page | `/admin/organizers` goes to `/student/dashboard` |
| draw-verification | shows that a completed draw passed every fairness check | "Yes. We re-checked this draw and everything matches." and every check is `is-ok` |
| draw-verification | asks a logged-out visitor to sign in before showing the evidence | Shows the "Sign in to see how this draw was checked" link and no verdict |

## Possible app issues

**No test found a functional bug:** all 11 tests passed the first time they ran against the stack.
The screenshots do show some things the team may want to look at. We did not change the app:

1. **Availability is not updated after a reservation.** After "Reserve and create order" succeeds, the
   same page still shows the old number ("993083 of 1000000"). The new number appears only after
   "Refresh availability" or a page reload. See `reservation-confirmed.png`.
2. **The hold expiry time is shown as a raw UTC timestamp**, e.g.
   `Hold expires 2026-12-02T15:35:34.021Z`. Students may find this hard to read.
3. **Next.js dev-mode badges** ("Rendering…" and the "N" button) appear in the screenshots because the
   app runs with `next dev`. This is not an app bug. It disappears with `next build && next start`.

Related findings from the JMeter tests, see `../../performance_test/README.md`:
- the published events list has no defined order and mixes in COMPLETED events;
- login has no rate limiting.

## Screenshots (`cypress/screenshots/`, taken by `cy.screenshot()` at the key moment of each test)

| File | Shows |
|---|---|
| `login.cy.js/login-success-dashboard.png` | Student dashboard after a successful login |
| `login.cy.js/login-wrong-password.png` | "Invalid email or password." error on the login page |
| `login.cy.js/login-empty-fields.png` | Validation messages under the empty email and password fields |
| `events.cy.js/events-list-test-event.png` | Lotteries list filtered to "Lab6 perf test event" |
| `events.cy.js/event-details-availability.png` | Event details: price, dates and ticket availability |
| `reserve-ticket.cy.js/reservation-confirmed.png` | Order confirmation with hold expiry and the "View order" button |
| `access-control.cy.js/access-logged-out-redirect.png` | Logged-out user sent to the login page with `returnTo` |
| `access-control.cy.js/access-student-blocked-organizer.png` | Student sent back to the dashboard with the "Organizer approval required" notice |
| `access-control.cy.js/access-student-blocked-admin.png` | Student sent back to the dashboard from an admin page |
| `draw-verification.cy.js/draw-verification-passed.png` | Draw fairness page: green verdict and 4 passed checks |
| `draw-verification.cy.js/draw-verification-signed-out.png` | Fairness page asking a logged-out visitor to sign in |

GUI screenshots from `npx cypress open` (C01, C02, …) are taken by hand. Save them in
`cypress/screenshots/gui/`.

## How to run

```sh
cd infrastructure && docker compose up -d   # API Gateway on :8080
cd ../frontend && npm run dev                 # front end on :3000 (separate terminal)
npm run cy:run                                # headless, all specs
npm run cy:open                               # interactive GUI
```
