# Sales Pipeline stage migration

`001-add-lead-pipeline-stage.sql` is a manual, additive migration for databases
created before `pipeline_stage` was added to `schema.sql`. This project does not
use Flyway or Liquibase, so application startup does not apply this migration.

Before applying it to a local database, stop the application and take a database
backup. Confirm that `trigger_lead` exists and does not already contain a
`pipeline_stage` column, then run the SQL once using the local MySQL client.
The new non-null column defaults all existing records to `NEW`; the existing
`status` values and all other columns remain untouched. Do not run this against
a shared database without the group's database owner coordinating the change.

For a fresh database, `src/main/resources/schema.sql` creates
`trigger_lead.pipeline_stage` directly, so do not also apply this migration.

The stage values in `PipelineStage` are provisional and require group approval.
