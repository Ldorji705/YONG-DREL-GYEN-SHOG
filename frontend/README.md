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

Open `http://localhost:3000/register` and register a development account, then sign in at `/login`. Public registration creates a student account. Successful login returns to the homepage. Use an existing organizer account to verify access to the organizer dashboard. The public registration form's name, password confirmation, and terms checkbox are UI fields. The Auth Service accepts and stores account information based on email and password only.

Next.js sends auth requests to the Gateway server-side, so browser CORS configuration is unnecessary. See `.env.example` for server-only configuration. Match `APP_ORIGIN` to the browser origin, including its port. For deployment use an HTTPS origin, a reachable Gateway URL, and either a mounted RSA public key or the PEM in `AUTH_JWT_PUBLIC_KEY`. Restart Next.js after changing the key. The default local key path points to the repository's Gateway public key.

## Smoke checks

- Open `/student/dashboard` and `/organizer/dashboard` before signing in. Both redirect to `/login`.
- Submit an invalid password, then valid student credentials. The first attempt shows an error and the second opens the homepage. Browse to Lotteries and Results and verify Log out stays visible.
- From the student session, open `/organizer/dashboard`. It redirects to the student dashboard.
- Select **Log out**, then reopen the student dashboard. It redirects to sign-in.
- Sign in with an existing organizer account and verify access to the organizer dashboard.

Verify the code with `npx tsc --noEmit` and `npm run build -- --webpack`.

## Checkout through results

The home and lottery listing pages read `GET /api/events/published`. Draft and cancelled events are excluded. Organizer event, payment review, and draw screens are linked from the organizer dashboard. Students can reserve an active lottery, view their orders, and start payment to see the backend amount. Uploading a proof schedules the Order review handoff. Accepting a proof and approving a payment are separate actions. Approval requires the organizer to verify receipt independently and attest to it.

My tickets and My winnings use the signed-in account’s records. Results shows published winning ticket and prize IDs. Sign in to view a draw’s fairness evidence. Dashboard counters and organizer winner management are still previews. The public Event and Payment APIs do not return organizer account details, and proof submission has no transaction-reference field.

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

### Apply the Auth migration and deploy

From the repository root, build Auth and Gateway before changing the development database:

```sh
mvn -f services/auth-service/pom.xml -DskipTests package
mvn -f api-gateway/pom.xml -DskipTests package
docker compose --env-file infrastructure/.env -f infrastructure/compose.yml config --quiet
docker compose --env-file infrastructure/.env -f infrastructure/compose.yml build auth-service api-gateway
docker exec -i yongdrel-mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot yongdrel_auth' \
  < services/auth-service/src/main/resources/db/migration/manual/V3__create_organizer_applications.sql
docker compose --env-file infrastructure/.env -f infrastructure/compose.yml up -d --no-deps --no-build auth-service
docker compose --env-file infrastructure/.env -f infrastructure/compose.yml up -d --no-deps --no-build api-gateway
```

The V3 script follows the Auth Service's existing manual migration convention and creates one table. Existing Auth users keep their roles. The administrator must set `ORGANIZER_PROVISIONING_ENABLED=true` and configure a strong, authorized `ORGANIZER_PROVISIONING_KEY` in gitignored `infrastructure/.env` before recreating Auth if review should be available. The review endpoints are internal to Auth and are absent from Gateway routing.

From a trusted operator terminal on the development host, list applications and optionally submit a decision. The key is entered with echo disabled and remains in the Python process. Check the applicant’s identity and organization before approving.

```sh
python3 - <<'PY'
import getpass, json
from urllib.request import Request, build_opener, HTTPRedirectHandler

class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None

base = 'http://127.0.0.1:8085/internal/admin/organizers/applications'
headers = {'X-Admin-Provisioning-Key': getpass.getpass('Admin provisioning key: ')}
client = build_opener(NoRedirect())
with client.open(Request(base, headers=headers), timeout=8) as response:
    print(json.dumps(json.load(response), indent=2))
with open('/dev/tty') as tty:
    print('Applicant email (empty to exit): ', end='', flush=True)
    email = tty.readline().strip()
    if email:
        print('Type approve or reject: ', end='', flush=True)
        decision = tty.readline().strip()
if email and decision in ('approve', 'reject'):
    payload = json.dumps({'email': email, 'approved': decision == 'approve'}).encode()
    with client.open(Request(base + '/decision', data=payload,
                    headers={**headers, 'Content-Type': 'application/json'}, method='POST'), timeout=8) as response:
        print('Decision HTTP', response.status)
PY
```

### Publish an event and add its bank QR

1. After application approval, sign in at `/organizer/login`. Open **Events** and set up the organization if needed.
2. Create a dedicated test event with a BTN price and ticket capacity. Set the UTC start before now and the end in the future. Choose **Publish as active**.
3. Open the published event in **Your events** and upload a PNG or JPEG bank QR. The upload supports one image per event, up to 512 KB and 1024 × 1024 pixels. Check the payee carefully before saving because replacement is unavailable.
4. Open `/lotteries` in another browser session and verify that the event appears. For a checkout test, sign in as a student, start payment on that student's order, and confirm the QR is visible without transferring money.

Deploy updated Payment Service before testing QR upload. Flyway applies the additive V5 migration on startup. Preserve the running inbound key and existing outbound credentials during any recreation. The QR is available through Payment Service only to the student who owns that pending payment. Scanability and the recipient account require human verification.
