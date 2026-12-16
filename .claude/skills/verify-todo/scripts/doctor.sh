#!/usr/bin/env bash
# Read-only: is this instance one this run started, alive, and answering? Exit 0 = worth driving.
source "$(dirname "$0")/env.sh"
ok=0
for role in backend frontend; do
  pidf="$VERIFY_STATE/$role.pid"
  port_var="VERIFY_$(echo $role | tr a-z A-Z)_PORT"; port="${!port_var}"
  if [ ! -f "$pidf" ]; then echo "FAIL $role: no pid file (not started by this run)"; ok=1; continue; fi
  pid="$(cat "$pidf")"
  if ! kill -0 "$pid" 2>/dev/null; then echo "FAIL $role: pid $pid is not running"; ok=1; continue; fi
  if ! lsof -a -p "$pid" -iTCP:"$port" -sTCP:LISTEN >/dev/null 2>&1; then echo "FAIL $role: pid $pid does not own port $port"; ok=1; continue; fi
  echo "ok   $role: pid $pid owns port $port"
done
code="$(curl -s -o /dev/null -w '%{http_code}' "$VERIFY_URL/api/todos")"
[ "$code" = "200" ] && echo "ok   GET $VERIFY_URL/api/todos -> 200 (proxy reaches backend)" || { echo "FAIL GET /api/todos via frontend -> $code"; ok=1; }
echo "     todos now: $(curl -s "$VERIFY_API/api/todos")"
if "$PYTHON" -c "import playwright" 2>/dev/null; then echo "ok   $PYTHON has playwright"; else echo "FAIL $PYTHON lacks playwright (pip install playwright && playwright install chromium, or set PYTHON)"; ok=1; fi
exit $ok
