# Sourced by the E2E scripts: starts and stops the reference sync server on port 8080.
# Its state lives in $SERVER_DATA, so stopping it simulates an outage, not data loss.

SERVER_PID=""

start_server() {
  RECEIPTVAULT_DEV_RESET=true JAVA_OPTS="-Xmx256m -Dreceiptvault.dataFile=$SERVER_DATA" \
    "$ROOT/server/build/install/server/bin/server" >>"$OUT/server.log" 2>&1 &
  SERVER_PID=$!
  for _ in $(seq 1 30); do
    curl -sf http://127.0.0.1:8080/health >/dev/null && return
    sleep 1
  done
  echo "server did not start, see $OUT/server.log" >&2
  exit 1
}

stop_server() {
  if [ -n "$SERVER_PID" ]; then
    kill "$SERVER_PID" 2>/dev/null && wait "$SERVER_PID" 2>/dev/null || true
  fi
  SERVER_PID=""
}

# Android devices reach the server on the Mac through `adb reverse`; Simulators share its network.
forward_port_if_android() {
  if command -v adb >/dev/null && adb devices | grep -q "^$1[[:space:]]"; then
    adb -s "$1" reverse tcp:8080 tcp:8080 >/dev/null
  fi
}
