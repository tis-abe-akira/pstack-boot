#!/usr/bin/env bash
# Stop only the processes launch.sh recorded. Removes state (pids, logs); keeps evidence.
source "$(dirname "$0")/env.sh"
for role in frontend backend; do
  pidf="$VERIFY_STATE/$role.pid"
  [ -f "$pidf" ] || continue
  pid="$(cat "$pidf")"
  if kill -0 "$pid" 2>/dev/null; then
    kill "$pid"; for i in $(seq 1 20); do kill -0 "$pid" 2>/dev/null || break; sleep 0.5; done
    kill -0 "$pid" 2>/dev/null && kill -9 "$pid"
  fi
  echo "stopped $role (pid $pid)"
done
# keep logs next to the evidence of the last run, drop the pid files
mkdir -p "$VERIFY_EVIDENCE"; cp "$VERIFY_STATE"/*.log "$VERIFY_EVIDENCE"/ 2>/dev/null || true
rm -rf "$VERIFY_STATE"
echo "evidence kept in $VERIFY_EVIDENCE"
