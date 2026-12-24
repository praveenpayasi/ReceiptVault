#!/usr/bin/env bash
# Cross-platform offline conflict scenario: an Android device and an iOS Simulator edit the
# same expense while the sync server is down, then both converge after a three-way merge.
#
# usage: scripts/e2e-conflict.sh <android-serial> <ios-simulator-udid>
# Needs: a debug build installed on both, Maestro on PATH (or ~/.maestro/bin), and the server
# built with `./gradlew :server:installDist`.
set -euo pipefail

ANDROID_DEVICE=${1:?android serial}
IOS_DEVICE=${2:?simulator udid}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
FLOWS="$ROOT/e2e/maestro/conflict"
OUT=${OUT:-"$ROOT/build/e2e-conflict"}
SERVER_DATA="$OUT/server-data.json"
MAESTRO=$(command -v maestro || echo "$HOME/.maestro/bin/maestro")
ANDROID_APP=com.praveenpayasi.receiptvault.debug
IOS_APP=com.praveenpayasi.receiptvault
source "$ROOT/scripts/sync-server.sh"

on_android() { "$MAESTRO" --device "$ANDROID_DEVICE" test --test-output-dir "$OUT/android" -e APP_ID=$ANDROID_APP "$FLOWS/$1"; }
on_ios() { "$MAESTRO" --device "$IOS_DEVICE" test --test-output-dir "$OUT/ios" -e APP_ID=$IOS_APP "$FLOWS/$1"; }

trap stop_server EXIT
mkdir -p "$OUT"
rm -f "$SERVER_DATA"
forward_port_if_android "$ANDROID_DEVICE"

echo "▶ online: Android creates, iOS receives"
start_server
curl -sf -X POST http://127.0.0.1:8080/dev/reset
on_android a1_create_and_sync.yaml
on_ios b1_receive.yaml

echo "▶ offline: both devices edit the same expense"
stop_server
on_android a2_edit_offline.yaml
sleep 5
on_ios b2_edit_offline.yaml

echo "▶ back online: sync and converge"
start_server
on_android sync_now.yaml
on_ios sync_now.yaml
on_android sync_now.yaml
on_android assert_merged.yaml
on_ios assert_merged.yaml
echo "✅ both devices converged on the merged expense"
