# Sales Pipeline database migrations

## Migration order

For an existing database that predates the Sales Pipeline, Lead Scoring, and
Lead Outcomes changes, apply migrations in order after checking each migration's
prerequisites:

1. `001-add-lead-pipeline-stage.sql`
2. `002-add-lead-score.sql`
3. `003-add-lead-lost-reason.sql`
4. `004-unique-contract-lead.sql`

For a fresh database, `database/schema/schema.sql` (identical to `spring-boot-app/src/main/resources/schema.sql`) already creates all
Phase 1–3 columns and the unique contract-to-lead index; do not apply migrations
on top of that schema.

`001-add-lead-pipeline-stage.sql` is a manual, additive migration for databases
created before `pipeline_stage` was added to `schema.sql`. This project does not
use Flyway or Liquibase, so application startup does not apply this migration.

Before applying it to a local database, stop the application and take a database
backup. Confirm that `trigger_lead` exists and does not already contain a
`pipeline_stage` column, then run the SQL once using the local MySQL client.
The new non-null column defaults all existing records to `NEW`; the existing
`status` values and all other columns remain untouched. Do not run this against
a shared database without the group's database owner coordinating the change.

For a fresh database, `database/schema/schema.sql` (identical to `spring-boot-app/src/main/resources/schema.sql`) creates
`trigger_lead.pipeline_stage` directly, so do not also apply this migration.

The stage values in `PipelineStage` are provisional and require group approval.

## Lead outcomes and contract conversion

`003-add-lead-lost-reason.sql` adds nullable `trigger_lead.lost_reason`. Existing
leads retain their current stage and legacy `status`; their lost reason remains
NULL until a lead is marked LOST.

Before applying `004-unique-contract-lead.sql`, run this read-only check against
the intended database:

```sql
SELECT lead_id, COUNT(*) AS contract_count
FROM trigger_contract
WHERE lead_id IS NOT NULL
GROUP BY lead_id
HAVING COUNT(*) > 1;
```

If the query returns any rows, stop before migration 004. Have the data owner
review and decide how each existing duplicate should be handled; do not delete,
merge, or reassign contracts automatically. Apply migration 004 only after the
duplicate check returns no rows. The migration adds a unique index, so one lead
can link to at most one contract. The existing non-unique `lead_id` index is
left intact. Standalone contracts can continue to use a NULL `lead_id`. Take a
backup and run each migration manually once; application startup does not apply
these migrations.

## Lead score migration

`002-add-lead-score.sql` adds `lead_score` with a default of `0` and nullable
`score_updated_at`. Existing records and their legacy `status` values are
preserved. After applying the migration, start the application; its initial
score refresh calculates scores for existing leads in batches. The refresh
then runs daily at local midnight using a lifecycle-managed executor, without
enabling global Spring `@Scheduled` handling. As with
migration 001, back up the local database, confirm the columns are absent, and
run the migration manually once. Do not run it against a shared database
without the group's database owner coordinating the change.
