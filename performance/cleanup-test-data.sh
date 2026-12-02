#!/usr/bin/env bash
# Removes everything setup-test-data.sh and the JMeter runs created, from every Yongdrel database.
#
# It collects the test IDs (organizer, tenant, event, and the 50 perf-test-user-* accounts), then
# deletes every row in any yongdrel_* table whose UUID columns hold one of those IDs: the event,
# its outbox and inventory, all JMeter reservations, the tenant, the users, and copies that other
# services stored after consuming the events (reporting, audit, user profiles, ...).
# The IDs are random UUIDs, so no other data can match. Counts are printed before deleting.
#
#   performance/cleanup-test-data.sh            # delete
#   DRY_RUN=1 performance/cleanup-test-data.sh  # only show what would be deleted
set -euo pipefail
cd "$(dirname "$0")"
# ENV_FILE / EMAIL_PATTERN let performance_test/ reuse this script
. "${ENV_FILE:-data/test-data.env}"
EMAIL_PATTERN=${EMAIL_PATTERN:-perf-test-user-%@perf-test.local}
set -a; . ../infrastructure/.env; set +a

# No "-i": docker exec -i would read stdin and swallow the rest of the while-read loop below.
sql() { docker exec -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" yongdrel-mysql mysql -uroot -N -B -e "$1" 2>&1 | grep -v "Using a password" || true; }

# auth_users.id may be BINARY(16) or CHAR(36)
ID_TYPE=$(sql "select data_type from information_schema.columns where table_schema='yongdrel_auth' and table_name='auth_users' and column_name='id'")
if [ "$ID_TYPE" = binary ]; then SEL="BIN_TO_UUID(id)"; else SEL="id"; fi
USER_IDS=$(sql "select $SEL from yongdrel_auth.auth_users where email like '$EMAIL_PATTERN'")

IDS="$EVENT_ID $TENANT_ID $ORGANIZER_ID $USER_IDS"
CHAR_LIST=$(for i in $IDS; do printf "'%s'," "$i"; done | sed 's/,$//')
BIN_LIST=$(for i in $IDS; do printf "UUID_TO_BIN('%s')," "$i"; done | sed 's/,$//')
echo "Test IDs: event $EVENT_ID, tenant $TENANT_ID, organizer $ORGANIZER_ID, $(echo "$USER_IDS" | grep -c . || true) users"

# Every UUID-like column in the application databases
COLS=$(sql "select table_schema, table_name, column_name, data_type from information_schema.columns
  where table_schema like 'yongdrel\_%' and table_schema not like '%\_test'
    and ((data_type='binary' and character_maximum_length=16) or (data_type in ('char','varchar') and character_maximum_length between 36 and 64))
    and table_name not like 'flyway%'")

TOTAL=0
while read -r schema table col type; do
  [ -z "$schema" ] && continue
  if [ "$type" = binary ]; then LIST=$BIN_LIST; else LIST=$CHAR_LIST; fi
  N=$(sql "select count(*) from \`$schema\`.\`$table\` where \`$col\` in ($LIST)")
  if [ "${N:-0}" -gt 0 ] 2>/dev/null; then
    echo "  $schema.$table.$col: $N row(s)"
    TOTAL=$((TOTAL + N))
    [ "${DRY_RUN:-0}" = 1 ] || sql "SET FOREIGN_KEY_CHECKS=0; delete from \`$schema\`.\`$table\` where \`$col\` in ($LIST); SET FOREIGN_KEY_CHECKS=1;"
  fi
done <<< "$COLS"

# Rows keyed by e-mail only
N=$(sql "select count(*) from yongdrel_auth.auth_users where email like '$EMAIL_PATTERN'")
echo "  yongdrel_auth.auth_users (by e-mail): $N row(s)"
[ "${DRY_RUN:-0}" = 1 ] || sql "delete from yongdrel_auth.auth_users where email like '$EMAIL_PATTERN'"

echo "Matched $TOTAL column match(es) by ID (one row can match on several columns)$([ "${DRY_RUN:-0}" = 1 ] && echo ' (dry run, nothing deleted)')."
if [ "${DRY_RUN:-0}" != 1 ]; then
  LEFT=0
  while read -r schema table col type; do
    [ -z "$schema" ] && continue
    if [ "$type" = binary ]; then LIST=$BIN_LIST; else LIST=$CHAR_LIST; fi
    N=$(sql "select count(*) from \`$schema\`.\`$table\` where \`$col\` in ($LIST)")
    LEFT=$((LEFT + ${N:-0}))
  done <<< "$COLS"
  echo "Rows still matching after cleanup: $LEFT"
fi
