# Data reconciliation procedure (manual, approval required)

**No reconciliation script exists or runs automatically.** The applications never change the
pipeline stage of legacy records (rule CL-4). A correction may only happen through this procedure:

1. Run the read-only diagnostics (`database/diagnostics/Q1…`, `Q2…`) and save the output to
   `test-evidence/reconciliation/`.
2. The **data owner** (to be named by the group, decision G10) reviews every row and records a
   per-row decision (e.g. "set to WON" / "leave as is").
3. Take a full backup (`mysqldump`) and record its file name.
4. Rehearse on a copy restored into a `_dev` database.
5. Obtain explicit written approval from the data owner (for example in the Pull Request).
6. Apply a reviewed, one-off script that changes only the listed rows, e.g.
   `UPDATE trigger_lead SET pipeline_stage = 'WON' WHERE lead_id IN (...) AND pipeline_stage = '<observed>'`,
   and inserts a `lead_action` row per lead:
   `Pipeline stage reconciled from <X> to WON (approved by <data owner>)`.
7. Re-run Q1 and store the result as evidence.

Approved one-off scripts would be stored in this folder, named with the date and approval reference.
They are never connected to application startup, tests or migrations.
No reconciliation of the original `crm` database is planned unless the data owner decides so.
