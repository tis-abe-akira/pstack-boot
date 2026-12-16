#!/usr/bin/env bash
# Start backend (in-memory H2, empty) and frontend (vite) on verification ports. Prints READY when usable.
set -euo pipefail
source "$(dirname "$0")/env.sh"
mkdir -p "$VERIFY_STATE" "$VERIFY_EVIDENCE"
if [ -f "$VERIFY_STATE/backend.pid" ] || [ -f "$VERIFY_STATE/frontend.pid" ]; then
  echo "A verification run is already recorded in $VERIFY_STATE. Run cleanup.sh first, or doctor.sh to reuse it." >&2; exit 1
fi
for p in "$VERIFY_BACKEND_PORT" "$VERIFY_FRONTEND_PORT"; do
  if lsof -iTCP:"$p" -sTCP:LISTEN >/dev/null 2>&1; then
    echo "Port $p is owned by a process this run did not start. Set VERIFY_BACKEND_PORT / VERIFY_FRONTEND_PORT to free ports." >&2; exit 1
  fi
done
cd "$REPO"
./gradlew --console=plain -q :backend:bootJar
JAR="$(ls backend/build/libs/*.jar | grep -v plain | head -1)"
java -jar "$JAR" --server.port="$VERIFY_BACKEND_PORT" >"$VERIFY_STATE/backend.log" 2>&1 </dev/null &
echo $! >"$VERIFY_STATE/backend.pid"
( cd frontend && API_PROXY_TARGET="$VERIFY_API" exec node_modules/.bin/vite --bypass-lock --host 127.0.0.1 --port "$VERIFY_FRONTEND_PORT" ) >"$VERIFY_STATE/frontend.log" 2>&1 </dev/null &
echo $! >"$VERIFY_STATE/frontend.pid"
# --bypass-lock: vite refuses a second dev server per project by default; a dev instance on 5173 may be the user's own.
# Ready = the list endpoint answers through the frontend proxy (the path a browser uses), not just that a port is open.
for i in $(seq 1 90); do
  if [ "$(curl -s -o /dev/null -w '%{http_code}' "$VERIFY_URL/api/todos")" = "200" ]; then
    echo "READY frontend=$VERIFY_URL backend=$VERIFY_API"; exit 0
  fi
  sleep 1
done
echo "Not ready after 90s. See $VERIFY_STATE/backend.log and frontend.log" >&2; exit 1
