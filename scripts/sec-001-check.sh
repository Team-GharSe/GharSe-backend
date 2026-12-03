#!/usr/bin/env bash
# GH-SEC-001 manual check: does the server now read the role from the database?
# Run from the repository root with the backend already running on localhost:8080.
# Needs curl, python3, and the mysql client (only for the deleted-user step).

BASE="http://localhost:8080/v1"
STAMP=$(date +%s)
PHONE_A="9$(echo "$STAMP" | tail -c 10)"
PHONE_B="8$(echo "$STAMP" | tail -c 10)"
BODY=$(mktemp)
PASS=0
FAIL=0

check() {  # name expected actual
    if [ "$2" = "$3" ]; then
        echo "PASS  $1"; PASS=$((PASS + 1))
    else
        echo "FAIL  $1  (expected $2, got $3)"; echo "      $(cat "$BODY")"; FAIL=$((FAIL + 1))
    fi
}

code() {  # method path [json] [token]  -> prints HTTP status, body in $BODY
    local args=(-s -o "$BODY" -w "%{http_code}" -X "$1" "$BASE$2" -H "Content-Type: application/json")
    [ -n "$3" ] && args+=(-d "$3")
    [ -n "$4" ] && args+=(-H "Authorization: Bearer $4")
    curl "${args[@]}"
}

json_field() {  # reads a field from the last response body, e.g. json_field data.token
    BODY_FILE="$BODY" KEYPATH="$1" python3 -c '
import json, os
d = json.load(open(os.environ["BODY_FILE"]))
for k in os.environ["KEYPATH"].split("."):
    d = d[k]
print(d)' 2>/dev/null
}

echo "== User A: register a buyer"
c=$(code POST /auth/register "{\"name\":\"Role Test A\",\"phone\":\"$PHONE_A\",\"password\":\"password123\"}")
check "register A" 200 "$c"
TOKEN_A=$(json_field data.token)

echo "== A is a buyer: seller-only endpoint must be refused"
c=$(code GET /seller/me/orders "" "$TOKEN_A")
check "buyer blocked from seller orders" 403 "$c"

echo "== A becomes a seller (old token is still in hand)"
c=$(code POST /seller/profile '{"businessName":"Role Test Store","latitude":19.0760,"longitude":72.8777}' "$TOKEN_A")
check "become seller" 200 "$c"

echo "== Same OLD token, now that A is a seller in the database"
c=$(code GET /seller/me/orders "" "$TOKEN_A")
check "old token now works as seller (needs GH-SEC-001)" 200 "$c"

echo "== User B: deleted user must be refused"
c=$(code POST /auth/register "{\"name\":\"Role Test B\",\"phone\":\"$PHONE_B\",\"password\":\"password123\"}")
check "register B" 200 "$c"
TOKEN_B=$(json_field data.token)
c=$(code GET /users/me "" "$TOKEN_B")
check "B works before deletion" 200 "$c"

DB_PASSWORD=$(grep '^DB_PASSWORD=' .env 2>/dev/null | cut -d= -f2-)
if [ -z "$DB_PASSWORD" ]; then
    echo "SKIP  delete B: DB_PASSWORD not found in ./.env (run from the repo root)"
else
    if mysql -u gharse_app -p"$DB_PASSWORD" gharse -e "DELETE FROM users WHERE phone='$PHONE_B';" 2>/tmp/sec001_mysql_err; then
        c=$(code GET /users/me "" "$TOKEN_B")
        check "deleted B refused" 401 "$c"
    else
        echo "FAIL  delete B in MySQL: $(cat /tmp/sec001_mysql_err)"; FAIL=$((FAIL + 1))
    fi
fi

rm -f "$BODY"
echo
echo "Passed: $PASS   Failed: $FAIL"