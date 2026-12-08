#!/usr/bin/env bash
# Verify local FCM: server up, device token registered, optional test order push.
set -euo pipefail

API="${API:-http://127.0.0.1:8080}"
LOG="${LOG:-/tmp/pacific-aqua-server.log}"
HDR=(-H 'Content-Type: application/json' -H 'X-Requested-With: XMLHttpRequest')

echo "== 1) API up? =="
CODE=$(curl -s -o /dev/null -w '%{http_code}' "$API/auth/me" || true)
echo "GET /auth/me → HTTP $CODE (401/403 = up; 000 = down)"
if [[ "$CODE" == "000" ]]; then
  echo "FAIL: API not reachable. Start local server with APP_FCM_ENABLED=true"
  exit 1
fi

echo
echo "== 2) FCM in logs? =="
if rg -q "FCM initialized" "$LOG" 2>/dev/null; then
  rg -n "FCM initialized|FCM disabled|FCM init failed" "$LOG" | tail -3
else
  echo "WARN: no FCM line in $LOG (server may have been started without APP_FCM_*)"
fi

echo
echo "== 3) Device tokens in DB =="
docker exec pacific-aqua-mysql mysql -N -upacific -ppacific pacific_aqua \
  -e "SELECT CONCAT('user_id=',user_id,' platform=',platform,' updated=',updated_at) FROM device_push_tokens ORDER BY updated_at DESC;" 2>/dev/null \
  || echo "(mysql query failed)"
CNT=$(docker exec pacific-aqua-mysql mysql -N -upacific -ppacific pacific_aqua -e "SELECT COUNT(*) FROM device_push_tokens;" 2>/dev/null || echo 0)
echo "token_count=$CNT"
if [[ "$CNT" == "0" ]]; then
  echo
  echo "FAIL: phone has not registered a push token yet."
  echo "On phone (same Wi‑Fi as Mac, APK → 192.168.0.145:8080):"
  echo "  1) Open Pacific Aqua Field"
  echo "  2) Login as helper (e.g. 9000000001 / helper123)"
  echo "  3) Allow Notifications"
  echo "  4) Re-run: ./scripts/verify-local-fcm.sh"
  exit 2
fi

if [[ "${SEND_TEST:-0}" != "1" ]]; then
  echo
  echo "OK so far. To assign a test order and watch FCM send:"
  echo "  SEND_TEST=1 HELPER_ID=<id> ./scripts/verify-local-fcm.sh"
  exit 0
fi

HELPER_ID="${HELPER_ID:?set HELPER_ID to the helper user id that owns the phone token}"
echo
echo "== 4) Create test order for helper $HELPER_ID =="
ADMIN_JSON=$(curl -s -X POST "$API/auth/login" "${HDR[@]}" \
  -d '{"phoneOrEmail":"9999999999","password":"admin123","appMode":"ADMIN","returnTokens":true}')
AT=$(python3 -c 'import json,sys; print(json.load(sys.stdin).get("accessToken",""))' <<<"$ADMIN_JSON")
if [[ -z "$AT" ]]; then
  echo "FAIL: admin login failed: $ADMIN_JSON"
  exit 1
fi

CUST=$(curl -s "$API/customers?q=" -H "Authorization: Bearer $AT" -H 'X-Requested-With: XMLHttpRequest')
CID=$(python3 -c 'import json,sys
d=json.load(sys.stdin)
items=d if isinstance(d,list) else d.get("items") or d.get("content") or []
print(items[0]["id"] if items else "")' <<<"$CUST")
PROD=$(curl -s "$API/products" -H "Authorization: Bearer $AT" -H 'X-Requested-With: XMLHttpRequest')
PID=$(python3 -c 'import json,sys
d=json.load(sys.stdin)
items=d if isinstance(d,list) else d.get("items") or d.get("content") or []
print(items[0]["id"] if items else "")' <<<"$PROD")
if [[ -z "$CID" || -z "$PID" ]]; then
  echo "FAIL: need at least one customer and product (customer=$CID product=$PID)"
  exit 1
fi

WHEN=$(python3 -c 'from datetime import datetime,timedelta,timezone; print((datetime.now(timezone.utc)+timedelta(hours=2)).strftime("%Y-%m-%dT%H:%M:%SZ"))')
BODY=$(python3 -c "import json; print(json.dumps({
  'customerId': int('$CID'),
  'helperId': int('$HELPER_ID'),
  'scheduledAt': '$WHEN',
  'deliveryAddress': 'FCM local test',
  'notes': 'local push verify',
  'lines': [{'productId': int('$PID'), 'qty': 1}]
}))")

echo "POST /orders …"
curl -s -X POST "$API/orders" -H "Authorization: Bearer $AT" "${HDR[@]}" -d "$BODY" | python3 -c 'import json,sys;d=json.load(sys.stdin);print("order", d.get("id"), "helper", d.get("helperId"), d.get("customerName"))'
sleep 2
echo
echo "== 5) FCM send logs =="
rg -n "FCM sent|FCM failed|No FCM tokens" "$LOG" | tail -10
echo
echo "Check the phone notification tray (app in background)."
