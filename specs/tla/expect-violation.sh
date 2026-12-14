#!/usr/bin/env bash
# Bug-model gate: green when TLC reports the named invariant violated (exit 12).
# Usage: expect-violation.sh <SpecName> <Invariant>
set -uo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if [[ $# -ne 2 ]]; then
    echo "Usage: $0 <SpecName> <Invariant>" >&2
    exit 2
fi

log="$(mktemp)"
trap 'rm -f "${log}"' EXIT
"${SCRIPT_DIR}/run-tlc.sh" "$1" | tee "${log}"
rc=${PIPESTATUS[0]}

if [[ ${rc} -eq 12 ]] && grep -q "Invariant $2 is violated" "${log}"; then
    echo "OK: $1 violates $2 as expected (TLC exit 12)."
    exit 0
fi
echo "Expected $1 to violate $2 (TLC exit 12), got exit ${rc}." >&2
exit 1
