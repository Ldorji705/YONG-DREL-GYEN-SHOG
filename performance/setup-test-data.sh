#!/usr/bin/env bash
# Creates the test data for the JMeter performance tests, through the API Gateway.
#
#   1. A test organizer token (minted with the dev RSA key, like services/*/scripts/api-smoke-test.sh).
#   2. A test tenant           -> POST /api/tenants
#   3. A test lottery event     -> POST /api/events  (ACTIVE, 1,000,000 tickets, open for sales now)
#      The event-service publishes event.created, and ticket-inventory-service creates the inventory row.
#   4. 50 test student accounts -> POST /api/auth/register, saved to data/users.csv
#
# All test data is tagged "perf-test" so cleanup-test-data.sh can remove it.
# Usage (from the repo root, with the Compose stack running):
#   performance/setup-test-data.sh
set -euo pipefail

cd "$(dirname "$0")"
GATEWAY_URL=${GATEWAY_URL:-http://localhost:8080}
JWT_PRIVATE_KEY=${JWT_PRIVATE_KEY:-../infrastructure/keys/private.pem}
USERS=${USERS:-50}
PASSWORD="PerfTest-Password-2026"
mkdir -p data

b64url() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }
# mint <sub-uuid> <role>  -> RS256 JWT valid for 4 hours
mint() {
  local now; now=$(date +%s)
  local h p s
  h=$(printf '{"alg":"RS256","typ":"JWT"}' | b64url)
  p=$(printf '{"iss":"yongdrel-auth","sub":"%s","aud":["yongdrel-api"],"iat":%d,"exp":%d,"role":"%s"}' \
        "$1" "$now" "$((now + 14400))" "$2" | b64url)
  s=$(printf '%s.%s' "$h" "$p" | openssl dgst -sha256 -sign "$JWT_PRIVATE_KEY" | b64url)
  printf '%s.%s.%s' "$h" "$p" "$s"
}

ORGANIZER_ID=$(uuidgen | tr 'A-Z' 'a-z')
ORG_TOKEN=$(mint "$ORGANIZER_ID" ORGANIZER)

echo "1) Creating test tenant"
TENANT_JSON=$(curl -fsS -X POST "$GATEWAY_URL/api/tenants" -H "Authorization: Bearer $ORG_TOKEN" \
  -H 'Content-Type: application/json' -d '{"name":"perf-test tenant"}')
TENANT_ID=$(echo "$TENANT_JSON" | jq -r '.id // .tenantId')
echo "   tenant $TENANT_ID"

echo "2) Creating test event (ACTIVE, 1,000,000 tickets)"
START=$(date -u -v-1d '+%Y-%m-%dT%H:%M:%S')
END=$(date -u -v+2d '+%Y-%m-%dT%H:%M:%S')
EVENT_JSON=$(curl -fsS -X POST "$GATEWAY_URL/api/events" -H "Authorization: Bearer $ORG_TOKEN" \
  -H 'Content-Type: application/json' -d @- <<EOF
{"tenantId":"$TENANT_ID","title":"perf-test load event","description":"JMeter performance test data - safe to delete",
 "status":"ACTIVE","startDate":"$START","endDate":"$END","maxTickets":1000000,"ticketPrice":10.00,"currency":"BTN"}
EOF
)
EVENT_ID=$(echo "$EVENT_JSON" | jq -r '.id')
echo "   event $EVENT_ID (status $(echo "$EVENT_JSON" | jq -r '.status'))"

echo "3) Waiting for ticket inventory"
for i in $(seq 1 30); do
  AV=$(curl -sS "$GATEWAY_URL/api/ticket-inventory/events/$EVENT_ID/availability" -H "Authorization: Bearer $ORG_TOKEN" || true)
  if echo "$AV" | jq -e '.available > 0' >/dev/null 2>&1; then echo "   $AV"; break; fi
  sleep 2
  [ "$i" = 30 ] && { echo "Inventory was not created: $AV"; exit 1; }
done

echo "4) Registering $USERS test students"
echo "email,password" > data/users.csv
for i in $(seq -w 1 "$USERS"); do
  EMAIL="perf-test-user-$i@perf-test.local"
  CODE=$(curl -sS -o /dev/null -w '%{http_code}' -X POST "$GATEWAY_URL/api/auth/register" \
    -H 'Content-Type: application/json' \
    -d "{\"email\":\"$EMAIL\",\"password\":\"$PASSWORD\",\"fullName\":\"Perf Test User $i\"}")
  [[ "$CODE" == 2* || "$CODE" == 409 ]] || { echo "register $EMAIL -> HTTP $CODE"; exit 1; }
  echo "$EMAIL,$PASSWORD" >> data/users.csv
done

cat > data/test-data.env <<EOF
ORGANIZER_ID=$ORGANIZER_ID
TENANT_ID=$TENANT_ID
EVENT_ID=$EVENT_ID
EOF
echo "Done. IDs saved in performance/data/test-data.env"
