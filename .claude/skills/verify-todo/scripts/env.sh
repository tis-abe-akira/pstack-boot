# Sourced by the other scripts. Ports differ from dev defaults (8080, 5173) so a verification run never touches a dev instance.
REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../../.." && pwd)"
export VERIFY_BACKEND_PORT="${VERIFY_BACKEND_PORT:-28180}"
export VERIFY_FRONTEND_PORT="${VERIFY_FRONTEND_PORT:-15173}"
export VERIFY_STATE="${VERIFY_STATE:-$REPO/build/verify-todo/state}"   # pids, logs; removed by cleanup
export VERIFY_EVIDENCE="${VERIFY_EVIDENCE:-$REPO/build/verify-todo/evidence}"  # proof; cleanup never removes it
export VERIFY_URL="http://127.0.0.1:$VERIFY_FRONTEND_PORT"
export VERIFY_API="http://127.0.0.1:$VERIFY_BACKEND_PORT"
# Python with Playwright. Override with PYTHON=... when python3 lacks it.
export PYTHON="${PYTHON:-python3}"
