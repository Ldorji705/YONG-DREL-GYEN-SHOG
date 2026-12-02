#!/usr/bin/env bash
# Creates dummy test data for the Lab 6 style JMeter test, through the API Gateway (localhost:8080).
#   1. Test organizer token, minted with the local dev RSA key (as services/*/scripts/api-smoke-test.sh do)
#   2. Test tenant                    POST /api/tenants
#   3. Test event "Lab6 perf test event", ACTIVE, 1,000,000 tickets   POST /api/events
#      (event-service publishes event.created; ticket-inventory-service creates the inventory)
#   4. 100 dummy students             POST /api/auth/register  ->  test_data.csv
# IDs are saved in test_data.env for cleanup_test_data.sh.
set -euo pipefail
cd "$(dirname "$0")"
G=${GATEWAY_URL:-http://localhost:8080}
KEY=${JWT_PRIVATE_KEY:-../infrastructure/keys/private.pem}
USERS=${USERS:-100}
PASSWORD="Lab6-Dummy-Password-2026"

b64url() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }
mint() {  # mint <sub> <role>
  local now h pl s; now=$(date +%s)
  h=$(printf '{"alg":"RS256","typ":"JWT"}' | b64url)
  pl=$(printf '{"iss":"yongdrel-auth","sub":"%s","aud":["yongdrel-api"],"iat":%d,"exp":%d,"role":"%s"}' "$1" "$now" "$((now+3600))" "$2" | b64url)
  s=$(printf '%s.%s' "$h" "$pl" | openssl dgst -sha256 -sign "$KEY" | b64url)
  printf '%s.%s.%s' "$h" "$pl" "$s"
}

ORGANIZER_ID=$(uuidgen | tr 'A-Z' 'a-z'); TOKEN=$(mint "$ORGANIZER_ID" ORGANIZER)
TENANT_ID=$(curl -fsS -X POST "$G/api/tenants" -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"name":"lab6 perf test tenant"}' | jq -r '.id // .tenantId')
echo "tenant $TENANT_ID"
START=$(date -u -v-1d '+%Y-%m-%dT%H:%M:%S'); END=$(date -u -v+2d '+%Y-%m-%dT%H:%M:%S')
EVENT_ID=$(curl -fsS -X POST "$G/api/events" -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d "{
  \"tenantId\":\"$TENANT_ID\",\"title\":\"Lab6 perf test event\",\"description\":\"Dummy data for JMeter - safe to delete\",
  \"status\":\"ACTIVE\",\"startDate\":\"$START\",\"endDate\":\"$END\",\"maxTickets\":1000000,\"ticketPrice\":10.00,\"currency\":\"BTN\"}" | jq -r .id)
echo "event  $EVENT_ID"
for i in $(seq 1 30); do
  A=$(curl -sS "$G/api/ticket-inventory/events/$EVENT_ID/availability" -H "Authorization: Bearer $TOKEN")
  echo "$A" | jq -e '.available > 0' >/dev/null 2>&1 && { echo "inventory $A"; break; }
  sleep 2
done

echo "email,password" > test_data.csv
for i in $(seq -w 1 "$USERS"); do
  E="lab6-student-$i@perf-test.local"
  C=$(curl -sS -o /dev/null -w '%{http_code}' -X POST "$G/api/auth/register" -H 'Content-Type: application/json' \
      -d "{\"email\":\"$E\",\"password\":\"$PASSWORD\",\"fullName\":\"Lab6 Student $i\"}")
  [[ $C == 2* || $C == 409 ]] || { echo "register $E -> $C"; exit 1; }
  echo "$E,$PASSWORD" >> test_data.csv
done
printf 'ORGANIZER_ID=%s\nTENANT_ID=%s\nEVENT_ID=%s\nEMAIL_PATTERN=lab6-student-%%@perf-test.local\n' "$ORGANIZER_ID" "$TENANT_ID" "$EVENT_ID" > test_data.env
echo "$USERS students written to test_data.csv"
