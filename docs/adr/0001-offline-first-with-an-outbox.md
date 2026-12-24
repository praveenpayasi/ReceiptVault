# 1. Offline first with a transactional outbox

## Context

Expenses are captured where the network is bad: restaurants, taxis, airports. Saving must never
wait for the server, and a change must never get lost between "saved" and "synced".

## Decision

- The local SQLite database (SQLDelight) is the single source of truth. Screens observe it as
  `Flow`s; nothing reads from the network directly.
- Every write is one transaction that updates the `expense` row **and** upserts a row in
  `sync_outbox`. One outbox row per expense, so repeated offline edits collapse into one push.
- Deletes are tombstones (`is_deleted = 1`) until the server acknowledged them.
- `local_rev` is incremented on every local write. A push only clears the outbox entry when the
  row still has the `local_rev` that was sent, so an edit made while a push is on the wire is
  pushed again instead of being marked as synced.
- Pulls are cursor based (`sequence` > cursor). The server also returns an `epoch`; when it
  changes (another server, or the same one started from scratch) the client forgets versions,
  merge bases and the cursor and uploads everything again.

## Consequences

- The UI is instant and works the same online and offline.
- Sync is retried by the engine while the app runs and by WorkManager / BGTaskScheduler after.
- Receipt images stay on the device in v1; only expense data is replicated.
