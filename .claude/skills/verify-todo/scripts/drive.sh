#!/usr/bin/env bash
# Usage: drive.sh <journey>   (add-list | complete-edit-delete | stale-tab-conflict | done-title-lock). Exit 0 = journey passed.
set -euo pipefail
source "$(dirname "$0")/env.sh"
exec "$PYTHON" "$(dirname "$0")/drive.py" "$@"
