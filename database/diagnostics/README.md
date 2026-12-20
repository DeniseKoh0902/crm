# Read-only diagnostics

These files contain **SELECT statements only**. They are never run by the applications, by tests
or by migrations. The data owner runs them manually against a database they choose, and saves
the output under `test-evidence/reconciliation/`.

| File | Purpose |
|---|---|
| `Q1-legacy-contract-linked-leads.sql` | Contract-linked leads whose `pipeline_stage` is not `WON` (legacy records, rules CL-4/CL-5) |
| `Q2-contract-lead-customer-mismatch.sql` | Contracts whose customer differs from the linked lead's customer |
