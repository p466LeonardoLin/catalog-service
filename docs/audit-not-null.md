# Exercise E3: making auditing mandatory safely

## The plan: two releases
1. Release N (this one)
   - V3 adds the two columns as NULLABLE (already shipped).
   - V4 backfills every existing row with 'unknown'.
   - The application always writes created_by / last_modified_by. For writes that have no
     authenticated user (for example the test-data loader) the auditor must then return a
     fallback such as 'system', otherwise a NULL would be written; in this release the
     auditor still returns nothing for anonymous writes, so V5 must wait until that is changed
     and verified.
2. Release N+1 (a later release)
   - V5 (docs/release-n-plus-1/V5__Make_user_audit_not_null.sql) adds NOT NULL.
   - By then no old instance is running and no NULL exists, so the constraint is safe.

## Why doing both in ONE release would break a rolling upgrade
A rolling upgrade replaces Pods one at a time, so for a while OLD and NEW instances run against
the SAME database.
- If the new release ran V3 + V4 + V5 at once, the new Pod's Flyway would add NOT NULL while old
  Pods are still serving. An old Pod does not know the new columns, so its INSERT / UPDATE leaves
  them NULL and fails with a not-null violation: users get errors during the deployment.
- If any row still had NULL, V5 itself would fail and the new Pod would never start
  (Flyway failure), so the rollout stops half-way.
- Rolling back would be hard: the old code cannot work against the constrained schema.
Splitting the change (expand, then backfill, then contract) keeps every schema version
compatible with both the previous and the next version of the code.
