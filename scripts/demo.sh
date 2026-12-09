#!/usr/bin/env bash
# End-to-end demo against a running stack (docker compose up). Needs curl and python3.
# Usage: ADMIN_PASSWORD=... ./scripts/demo.sh [base-url]
set -euo pipefail
BASE=${1:-http://localhost:8080}
ADMIN_PASSWORD=${ADMIN_PASSWORD:-change-me-local-admin}
RUN=$(date +%s)
PY=python3; "$PY" -c "" 2>/dev/null || PY=python  # Windows: python3 may be a Store stub
json() { $PY -c "import sys,json;print(json.load(sys.stdin)$1)"; }
post() { curl -s -H 'Content-Type: application/json' "$@"; }

for u in asha ravi; do
  post "$BASE/api/auth/register" -d "{\"username\":\"$u$RUN\",\"password\":\"$u-password-1\"}" >/dev/null
done
TA=$(post "$BASE/api/auth/login" -d "{\"username\":\"asha$RUN\",\"password\":\"asha-password-1\"}" | json "['accessToken']")
TR=$(post "$BASE/api/auth/login" -d "{\"username\":\"ravi$RUN\",\"password\":\"ravi-password-1\"}" | json "['accessToken']")
TAD=$(post "$BASE/api/auth/login" -d "{\"username\":\"admin\",\"password\":\"$ADMIN_PASSWORD\"}" | json "['accessToken']")

ASHA=$(post -H "Authorization: Bearer $TA" "$BASE/api/accounts" -d "{\"handle\":\"asha$RUN\",\"displayName\":\"Asha\"}" | json "['id']")
post -H "Authorization: Bearer $TR" "$BASE/api/accounts" -d "{\"handle\":\"ravi$RUN\",\"displayName\":\"Ravi\"}" >/dev/null

echo "1. Admin deposits Rs 5,000 into asha$RUN@paisaproof"
post -H "Authorization: Bearer $TAD" -H "Idempotency-Key: deposit-$RUN" "$BASE/api/admin/deposits" \
  -d "{\"toUpiHandle\":\"asha$RUN@paisaproof\",\"amountPaise\":500000,\"note\":\"cash\"}" | json "['status']"

echo "2. Asha pays Ravi Rs 1,250 rent, and her app retries the same request (network blip)"
for attempt in first retry; do
  printf '   %-6s -> ' "$attempt"
  curl -s -o /dev/null -w 'HTTP %{http_code}\n' -H 'Content-Type: application/json' -H "Authorization: Bearer $TA" \
    -H "Idempotency-Key: rent-$RUN" "$BASE/api/transfers" \
    -d "{\"fromAccountId\":$ASHA,\"toUpiHandle\":\"ravi$RUN@paisaproof\",\"amountPaise\":125000,\"note\":\"rent\"}"
done
echo "   Asha's balance: $(curl -s -H "Authorization: Bearer $TA" "$BASE/api/accounts/$ASHA" | json "['balance']") (charged once)"

echo "3. Asha tries to send Rs 10,000 she doesn't have"
curl -s -H 'Content-Type: application/json' -H "Authorization: Bearer $TA" -H "Idempotency-Key: big-$RUN" \
  "$BASE/api/transfers" -d "{\"fromAccountId\":$ASHA,\"toUpiHandle\":\"ravi$RUN@paisaproof\",\"amountPaise\":1000000}" \
  | $PY -c "import sys,json;t=json.load(sys.stdin);print('  ',t['status'],t['rejectReason'])"

echo "4. Reconciliation (debits == credits, every balance == its ledger)"
curl -s -H "Authorization: Bearer $TAD" "$BASE/api/admin/reconciliation" \
  | $PY -c "import sys,json;r=json.load(sys.stdin);print('   balanced:',r['balanced'],'| accounts:',r['accountsChecked'],'| mismatches:',len(r['mismatches']))"
