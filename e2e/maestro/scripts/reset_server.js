// Empties the reference sync server so every flow starts from the same state.
// Requires the server to run with RECEIPTVAULT_DEV_RESET=true, as scripts/run-e2e.sh does.
const response = http.post(SERVER_URL + '/dev/reset', { body: '' })
if (response.status !== 204) {
  throw new Error('Could not reset the sync server: HTTP ' + response.status)
}
