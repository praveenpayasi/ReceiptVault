# 2. Conflicts are resolved with a field-level three-way merge

## Context

Two devices can edit the same expense while offline. Last-writer-wins on the whole record
would silently drop one person's change, for example a corrected amount.

## Decision

- Every record carries a server `version`. A push says which version it was based on; the
  server answers `Applied`, `Conflict` (with its current copy) or `Rejected`.
- The client keeps the last state both sides agreed on (`expense_base`) and merges
  `base`, `local` and `remote` per field in `ConflictResolver` (shared `domain` code):
  - a field changed on one side keeps that change;
  - a field changed on both sides goes to the newer `updatedAt`, ties broken by device id;
  - amount and currency are one `Money` value, so they are never mixed from two devices;
  - delete vs. edit: the newer action wins, so an edit after a delete restores the expense.
- A retry of a push whose response was lost is recognised by identical content and treated
  as applied, so it never creates a conflict with itself.

## Consequences

- Non-overlapping edits from two devices both survive, which the cross-device E2E scenario
  (`scripts/e2e-conflict.sh`) checks on a real Android phone and an iOS Simulator.
- Conflicts that had to pick a winner are written to the sync activity log.
