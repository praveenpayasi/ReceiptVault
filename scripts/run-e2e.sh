#!/usr/bin/env bash
# Runs the Maestro smoke flows on one device against a fresh local sync server.
#
# usage: scripts/run-e2e.sh <device-id> [app-id]
#   Android: scripts/run-e2e.sh <adb-serial> com.praveenpayasi.receiptvault.debug
#   iOS:     scripts/run-e2e.sh <simulator-udid>
# Needs: the debug app installed, Maestro on PATH (or ~/.maestro/bin) and `./gradlew :server:installDist`.
set -euo pipefail

DEVICE=${1:?device id}
APP_ID=${2:-com.praveenpayasi.receiptvault}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
OUT=${OUT:-"$ROOT/build/e2e/$DEVICE"}
SERVER_DATA="$OUT/server-data.json"
MAESTRO=$(command -v maestro || echo "$HOME/.maestro/bin/maestro")
source "$ROOT/scripts/sync-server.sh"

trap stop_server EXIT
mkdir -p "$OUT"
rm -f "$SERVER_DATA"
forward_port_if_android "$DEVICE"
start_server
"$MAESTRO" --device "$DEVICE" test --test-output-dir "$OUT" -e APP_ID="$APP_ID" "$ROOT/e2e/maestro"
