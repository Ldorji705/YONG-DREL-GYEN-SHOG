#!/usr/bin/env bash
# Deletes the dummy data made by setup_test_data.sh (event, inventory, reservations, tenant, lab6-student-* users,
# and copies kept by other services). Uses the shared cleanup in ../performance. DRY_RUN=1 to preview.
set -euo pipefail
cd "$(dirname "$0")"
. ./test_data.env
ENV_FILE="$PWD/test_data.env" EMAIL_PATTERN="$EMAIL_PATTERN" ../performance/cleanup-test-data.sh
