# Sales Pipeline — parity specification (Spring Boot ↔ OSGi)

Functional reference: the Spring Boot Phase 1–3 implementation (commits `1b768c2`, `4f5de94`).
Both implementations must satisfy the same shared test-case IDs.

## Data model (shared, unchanged)

- `trigger_lead`: `pipeline_stage VARCHAR(32) NOT NULL DEFAULT 'NEW'`, `lead_score INT`,
  `score_updated_at DATETIME`, `lost_reason VARCHAR(200)`; legacy `status` kept separately.
- `lead_action`: `action VARCHAR(255)`, `date_time` (stage/outcome history).
- `trigger_contract`: unique key `uk_trigger_contract_lead_id (lead_id)`.

**Authorization (shared):** a manager may act on any lead; others only on leads assigned to them;
an unassigned lead means access denied (never an exception).

## Use cases

| UC | Business rules | Spring Boot (existing) | OSGi (planned) | Shared tests |
|---|---|---|---|---|
| SP1 Board | Stages in enum order; manager sees all, others see assigned; sort `createdAt` desc, `leadId` desc; 50 per page; page past the end shows the last page; missing stage is an error | `PipelineController` GET `/employee/pipeline`, `PipelineServiceImpl.getPipelineBoard` | `PipelineBoardServlet`, `JdbcPipelineDao.findVisible`, page size from Configuration Admin | SP1-T1…T4 |
| SP2 Move | Exact stage name (trimmed); WON/LOST refused ("Use the lead outcome controls…"); row locked; same stage = no change, no history; **CL-2**; history text `Pipeline stage changed from X to Y` (≤ 255); leaving LOST clears `lost_reason`; score recalculated | `moveLead` | Same rules in one `TransactionRunner` block with `SELECT … FOR UPDATE` | SP2-T1…T7, T5a–c |
| SP3 Outcome | WON or LOST only; LOST needs trimmed reason of 1–200 characters; **CL-1**; **CL-8 per G7**; same stage + same reason = no change; text `Outcome changed X -> Y[; reason: r]` or `Lost reason updated: r`; WON stores NULL reason | `updateOutcome`, `LeadOutcomeRequest` | `PipelineOutcomeServlet`, same validation in the service | SP3-T1…T8, T9a–d |
| SP4 History | Only entries with the three history prefixes; ordered by time then id; same authorization | `getStageHistory` | `findHistory` (SQL prefix filter) | SP4-T1…T3 |
| SP5 Score | **Unchanged:** scheduled 40, meeting-to-schedule 30, assign-to-sales 20, else 0; phone on lead or customer +15 once; customer email +15; latest action ≤7 days 30, 8–30 days 20, 31–90 days 10, else 0; future action 0; max 100 | `LeadScoringServiceImpl`, `LeadScoringPolicy` | Same calculation as plain Java in `crm-osgi-pipeline` | Shared input/expected table (28 cases) |
| SP6 Refresh | Recalculate after lead save, LeadAction save, customer phone/email change; batches of 100 by `leadId`; startup + local midnight; retry 60 s doubling, capped 15 min | Service hooks, `LeadScoreRefreshScheduler` | DS component with executor in `@Activate`/`@Deactivate`; `crm.scoring` config; customer module holds an optional reference | SP6-T1…T4 (T4 against a real test DB) |
| SP7 Conversion | Lead exists, authorized, WON, has customer; row locked; existing contract returned; contract customer = lead customer, owner = creator; unique index as safeguard; **CL-3** | `ContractServiceImpl.convertWonLead` | `crm-osgi-contract` service using the pipeline API | SP7-T1…T6 |
| SP-LEG Legacy | **CL-4**, **CL-7** | — | — | L1, L2 |

## Contract-linked leads (rules CL-1 … CL-8)

*Contract-linked lead*: a lead referenced by `trigger_contract.lead_id`.
*New conversion*: contract created from a WON lead via SP7.
*Legacy record*: contract-linked lead whose `pipeline_stage` is not `WON` (migration 001 set all existing leads to NEW).

| ID | Rule |
|---|---|
| CL-1 | A contract-linked lead cannot be marked LOST, regardless of its current stage. Message: "A lead linked to a contract cannot be marked LOST." |
| CL-2 | A contract-linked lead cannot undergo an ordinary stage transition (SP2). A request for its current stage is a no-op without history. Message: "A lead linked to a contract cannot change pipeline stage." |
| CL-3 | Only a WON lead can be converted; after conversion it stays WON (CL-1 and CL-2 block every exit). |
| CL-4 | The application never changes a legacy record's stage automatically (startup, score refresh, migrations, tests). |
| CL-5 | Legacy records are identified only with `database/diagnostics/Q1-legacy-contract-linked-leads.sql` (read-only). |
| CL-6 | Any data correction follows `database/reconciliation/README.md` (review, backup, explicit data-owner approval). |
| CL-7 | UI shows "Contract linked" and hides move/LOST controls; legacy records also show "Legacy stage — pending data-owner review". The server enforces CL-1/CL-2 regardless of the UI. |
| CL-8 | **Open (G7):** may a legacy record be marked WON through the outcome control? Recommended: no. |

### Gap between these rules and the current Spring code (to be fixed in a later PR)

| Rule | Current Spring behaviour | Change |
|---|---|---|
| CL-1 | Blocks LOST only when already WON (`PipelineServiceImpl` line ~146) | Block whenever a contract exists |
| CL-2 | Already refuses all moves (line ~100) but says "must remain WON" | Message only |
| CL-7 | Controls not hidden | Template change |
| CL-8 | Allows WON | Depends on G7 |

### Test cases for contract-linked leads

- T5a legacy NEW lead with contract cannot be moved; no DB change.
- T5b converted WON lead cannot be moved.
- T5c move of a contract-linked lead to its current stage is a no-op without history.
- T9a legacy NEW lead with contract cannot be marked LOST.
- T9b converted WON lead cannot be marked LOST.
- T9c legacy lead marked WON follows G7.
- T9d any refused request leaves the database unchanged.
- L1 startup and full score refresh leave legacy `pipeline_stage` unchanged.
- L2 board shows the legacy label and no controls.

## Proposed corrections (approval pending)

- P1 editing a lead preserves `lost_reason` (audit issue 4).
- P2 CL-1/CL-2 as above (audit issue 5).
- P3 customer phone/email change detection compares old values before saving (audit finding N4).
