# Yongdrel Gyenshog

CST Digital Lottery Platform frontend built with Next.js App Router, TypeScript, Tailwind CSS, and React Hook Form with Zod validation.

## Development

From the repository root, with the API Gateway running on port 8080:

```sh
curl -fsS http://localhost:8080/actuator/health
cd frontend
npm ci
APP_ORIGIN=http://localhost:3000 API_GATEWAY_URL=http://localhost:8080 npm run dev
```

Open `http://localhost:3000/register` and register a development account, then sign in at `/login`. Public registration creates a student account. Successful login routes by the verified JWT role. Use an approved organizer account at `/organizer/login` to verify organizer access. The public registration form's name, password confirmation, and terms checkbox are UI fields. The Auth Service accepts and stores account information based on email and password only.

Next.js sends auth requests to the Gateway server-side, so browser CORS configuration is unnecessary. See `.env.example` for server-only configuration. Match `APP_ORIGIN` to the browser origin, including its port. For deployment use an HTTPS origin, a reachable Gateway URL, and either a mounted RSA public key or the PEM in `AUTH_JWT_PUBLIC_KEY`. Restart Next.js after changing the key. The default local key path points to the repository's Gateway public key.

## Dashboard visual and session checklist

Run the app with the Development commands above. There is no frontend test runner configured; verify these behaviors manually:

1. Sign in at `/login` as a student: the verified USER session opens `/student/dashboard`; refresh and confirm it stays there.
2. Sign in at `/organizer/login` as an approved organizer: it opens `/organizer/dashboard`; refresh and confirm it stays there.
3. Open `/organizer/events`, refresh, and confirm the nested route remains. Repeat on `/student/orders`.
4. With an expired or invalid session, open a nested portal route; confirm it goes to that portal’s sign-in, then after valid login returns to the original path.
5. From a student session open `/organizer/dashboard`, then from an organizer session open `/student/dashboard`; each redirects to its role’s dashboard. The student redirect includes a generic approval/access notice; organizer login reports the actual pending or rejected status.
6. While signed out, open either dashboard and confirm it sends you to the matching sign-in page. Log in and confirm the original dashboard path is restored.
7. From the student dashboard, click Home, Explore lotteries, How it works, and Results; confirm each lands on the matching home section.
8. Confirm the organizer navbar contains only the logo and Log out, with organizer navigation in the sidebar. At phone width, confirm the sidebar becomes a keyboard-accessible menu.
9. At phone width, verify both dashboards fit the viewport and their cards remain readable.

Verify the code with `npx tsc --noEmit` and `npm run build -- --webpack`.

## Checkout through results

The home and lottery listing pages read `GET /api/events/published`. Draft and cancelled events are excluded. Organizer event, payment review, and draw screens are linked from the organizer dashboard. Students can reserve an active lottery, view their orders, and start payment to see the backend amount. Uploading a proof schedules the Order review handoff. Accepting a proof and approving a payment are separate actions. Approval requires the organizer to verify receipt independently and attest to it.

My tickets and My winnings use the signed-in account’s records. Winning students can submit an idempotent prize claim from My winnings and view its status. Claim review, approval, and fulfillment remain admin-only and have no frontend screen. Results shows published winning ticket and prize IDs. Sign in to view a draw’s fairness evidence. Dashboard counters and organizer winner management are still previews. The public Event and Payment APIs do not return organizer account details, and proof submission has no transaction-reference field.

### Development backend rollout

From the repository root, compile only the services with changes:

```sh
mvn -f services/event-service/pom.xml -DskipTests package
mvn -f services/payment-service/pom.xml -DskipTests package
mvn -f services/winner-service/pom.xml -DskipTests package
mvn -f api-gateway/pom.xml -DskipTests package
docker compose --env-file infrastructure/.env -f infrastructure/compose.yml --profile draw config --quiet
docker compose --env-file infrastructure/.env -f infrastructure/compose.yml --profile draw build event-service payment-service winner-service api-gateway
```

Recreate only these four services after verifying available Docker memory, current Flyway history, and effective environment. Reuse the existing Payment inbound key with the verified process-local override if Compose differs. This revision adds no migration. For a full checkout test, use an isolated development stack with an authorized organizer, a synthetic student and event, and these Compose switches explicitly set to true for that isolated deployment: `PAYMENT_REVIEW_WORKER_ENABLED`, `PAYMENT_OUTBOX_DISPATCHER_ENABLED`, and `TICKET_ISSUANCE_PAYMENT_LISTENER_ENABLED`. They default to false. Keep the shared development worker and listener disabled until their pending work and the intended test are verified.

Run the frontend as shown above. If port 3000 is occupied, keep the frontend URL and `APP_ORIGIN` aligned:

```sh
cd frontend
APP_ORIGIN=http://localhost:3001 API_GATEWAY_URL=http://localhost:8080 npm run dev -- --port 3001
```

The CST campus background uses the supplied aerial image with CSS overlays.

## Organizer portal

Use `/organizer/register` to submit an application and `/organizer/login` to check its status. The registration transaction creates a standard user and a pending application. After approval, sign in again to receive an organizer session. Open **Events** from the organizer dashboard to set up your organization in Tenant Service if you have none. The registration form collects organization details for the administrator’s review. Tenant ownership is established separately through the authenticated Tenant Service endpoint.

### Review organizer applications

The administrator area is `/admin` (or `/admin/organizers`); sign in at `/admin/login` with an account whose `ADMIN` role was issued by Auth Service. The frontend verifies the signed JWT and stores it in the existing HTTP-only session cookie. Review requests go through the Gateway with that JWT, and both the Gateway and Auth Service enforce the ADMIN role. The old organizer provisioning-key endpoint has been removed.

For a local first-admin bootstrap, run these commands from the repository root (not `frontend`). The Auth and Gateway Dockerfiles copy already-built Maven JARs, so package both before rebuilding; otherwise the running images may not contain the migration configuration or admin route. Start MySQL and RabbitMQ, then start Auth Service so Flyway applies the schema migration. Bootstrap is one-shot and refuses to overwrite an existing account or create a second administrator. The Python prompt reads from the terminal in bash and zsh without putting the password in shell history:

```sh
mvn -f services/auth-service/pom.xml -DskipTests package
mvn -f api-gateway/pom.xml -DskipTests package
docker compose --env-file infrastructure/.env -f infrastructure/compose.yml build auth-service api-gateway
docker compose --env-file infrastructure/.env -f infrastructure/compose.yml up -d mysql rabbitmq config-server
docker compose --env-file infrastructure/.env -f infrastructure/compose.yml up -d --no-deps auth-service api-gateway
python3 -c '
import getpass
import os
import subprocess

environment = os.environ.copy()
environment["ADMIN_BOOTSTRAP_EMAIL"] = input("First admin email: ").strip()
environment["ADMIN_BOOTSTRAP_PASSWORD"] = getpass.getpass(
    "First admin password (12-72 UTF-8 bytes): "
)
subprocess.run([
    "docker", "compose", "--env-file", "infrastructure/.env",
    "-f", "infrastructure/compose.yml", "run", "--rm", "--no-deps",
    "-e", "ADMIN_BOOTSTRAP_EMAIL", "-e", "ADMIN_BOOTSTRAP_PASSWORD",
    "auth-service", "--spring.main.web-application-type=none",
    "--app.admin.bootstrap.enabled=true",
    "--app.organizer.outbox.enabled=false",
], env=environment, check=True)
'
```

Flyway applies `V4__secure_organizer_request_review.sql` when Auth Service starts; do not apply it manually. It adds request UUIDs, reviewer/rejection fields, append-only decision audit storage, and the approval outbox. Bootstrap reads credentials only from the two environment variables passed to the one-shot container and does not print them. Use an email not already registered as an account.

End-to-end organizer onboarding:

```sh
cd frontend
APP_ORIGIN=http://localhost:3000 API_GATEWAY_URL=http://localhost:8080 npm run dev
```

1. Open `http://localhost:3000/organizer/register` and submit an organizer application.
2. Open `http://localhost:3000/admin/login`, sign in as the bootstrapped administrator, choose **Pending**, then approve the request.
3. Sign in at `http://localhost:3000/organizer/login` with the applicant credentials. Open **Events**, set up the tenant if needed, then create an event.

Approval events are durable and retried through the Auth outbox. Notification Service currently has no concrete `NotificationDeliveryPort` adapter, so it can consume and render the approval event but cannot send real email until that adapter is supplied and configured.

### Publish an event and add its bank QR

1. After application approval, sign in at `/organizer/login`. Open **Events** and set up the organization if needed.
2. Create a dedicated test event with a BTN price and ticket capacity. Enter the start and end in your browser’s local timezone; the form converts them to UTC. For an active event, set the start before now and the end in the future.
3. Open the published event in **Your events** and upload a PNG or JPEG bank QR. The upload supports one image per event, up to 512 KB and 1024 × 1024 pixels. Check the payee carefully before saving because replacement is unavailable.
4. Open `/lotteries` in another browser session and verify that the event appears. For a checkout test, sign in as a student, start payment on that student's order, and confirm the QR is visible without transferring money.

Deploy updated Payment Service before testing QR upload. Flyway applies the additive V5 migration on startup. Preserve the running inbound key and existing outbound credentials during any recreation. The QR is available through Payment Service only to the student who owns that pending payment. Scanability and the recipient account require human verification.
