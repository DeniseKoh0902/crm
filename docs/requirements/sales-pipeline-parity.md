# M2 Sales Pipeline — parity specification (Spring Boot ↔ OSGi)

- **Module owner:** Shaif Ahmad Bin Tufail Ahmad (24067901).
- **Functional reference:** the Spring Boot Phase 1–3 implementation (commits `1b768c2`, `4f5de94`) and the group report, section 5.1 (pages 7–8).
- **Rule:** both implementations satisfy the same rules and the same shared test-case IDs. The OSGi version is a separate implementation (Declarative Services, JDBC) and does not reuse the Spring code.

## Use cases (group report) and their specification IDs

| Catalogue ID | Use case (report) | Spec section | Spring Boot | OSGi |
|---|---|---|---|---|
| M2-UC01 | Calculate lead score | SP5 score, SP6 refresh | IMPLEMENTED (refresh partially, N4) | NOT IMPLEMENTED |
| M2-UC02 | View pipeline board | SP1 | IMPLEMENTED | NOT IMPLEMENTED |
| M2-UC03 | Move lead between stages | SP2, SP4 history | IMPLEMENTED | NOT IMPLEMENTED |
| M2-UC04 | Mark lead as won or lost | SP3 | PARTIALLY IMPLEMENTED (CL-1 gap, D1) | NOT IMPLEMENTED |
| M2-UC05 | Convert won lead to contract | SP7 | IMPLEMENTED | NOT IMPLEMENTED |
| M2-UC06 | View sales forecast report | SP8 | **NOT IMPLEMENTED** | NOT IMPLEMENTED |

Report test cases mapped: TC2.1 → SP2-T1; TC2.2 → SP3-T2; TC2.3 → SP7-T1 (pre-filled form); TC2.4 → SP8-T1.

## Data model (shared)

- `trigger_lead`: `pipeline_stage VARCHAR(32) NOT NULL DEFAULT 'NEW'`, `lead_score INT NOT NULL DEFAULT 0`, `score_updated_at DATETIME`, `lost_reason VARCHAR(200)`. The legacy `status` is kept separately and unchanged.
- `lead_action`: `action VARCHAR(255)`, `date_time` (stage and outcome history).
- `trigger_contract`: unique key `uk_trigger_contract_lead_id (lead_id)` (at most one contract per lead).
- **Six stages (G5, keep):** NEW, QUALIFIED, PROPOSAL, NEGOTIATION, WON, LOST.
- **No estimated-value field exists** (see SP8).

## Shared rules

**Visibility and authorization.** A manager can see and act on all leads. An employee can see and act only on leads assigned to them. An unassigned lead means access is denied (never an exception).

**SP1 Board (M2-UC02)**
- Stages are shown in enum order.
- Sorted by `createdAt` newest first, then `leadId` newest first.
- 50 leads per page; a page number past the end shows the last page.
- A lead with no stage is an error.
- Each card shows the priority score.

**SP2 Move (M2-UC03)**
- The stage name must match exactly after trimming.
- WON/LOST are refused with: "Use the lead outcome controls…".
- The lead row is locked for the update.
- A request for the current stage changes nothing and writes no history.
- **CL-2** applies.
- History text: `Pipeline stage changed from X to Y` (at most 255 characters).
- Leaving LOST clears `lost_reason`.
- The score is recalculated afterwards.

**SP3 Outcome (M2-UC04)**
- The outcome must be WON or LOST.
- LOST needs a reason: trimmed, 1–200 characters.
- **CL-1** applies; **CL-8** follows decision G7.
- Same stage with the same reason changes nothing.
- History text: `Outcome changed X -> Y[; reason: r]`, or `Lost reason updated: r`.
- WON stores a NULL reason.

**SP4 History (M2-UC03 / M2-UC09)**
- Only entries starting with one of the three history prefixes are shown.
- Ordered by time, then id.
- Same authorization as above.

**SP5 Score (M2-UC01) — unchanged**

| Item | Points |
|---|---|
| Status `scheduled` | 40 |
| Status `meeting-to-schedule` | 30 |
| Status `assign-to-sales` | 20 |
| Any other status | 0 |
| Phone on the lead or on the customer (counted once) | +15 |
| Customer email | +15 |
| Latest LeadAction within 7 days | 30 |
| Latest LeadAction 8–30 days ago | 20 |
| Latest LeadAction 31–90 days ago | 10 |
| Older, or none | 0 |
| Latest LeadAction dated in the future | 0 |

The maximum is 100. Business limitation: a LeadAction timestamp records a CRM action, not proof of real customer engagement.

**SP6 Score refresh (M2-UC01)**
- Recalculate after a lead is saved, after a LeadAction is saved, and after a customer's phone or email changes.
- Full refresh in batches of 100, ordered by `leadId`.
- Runs at startup and then at local midnight.
- Retry delay starts at 60 s, doubles each time, capped at 15 min.
- Known gap: the customer-change trigger is probably ineffective under real JPA (N4); test SP6-T4 must use a real test database.

**SP7 Contract conversion (M2-UC05)**
- The lead must exist, the user must be permitted, the lead must be WON and must have a customer.
- The lead row is locked.
- An existing contract is returned instead of creating a second one (duplicate prevention), backed by the unique index.
- The contract form is pre-filled. The contract's customer is the lead's customer; its owner is the creator.
- **CL-3** applies.

**SP8 Sales forecast (M2-UC06)** — see the forecast section below.

## Contract-linked leads (rules CL-1 … CL-8)

These rules apply **identically in Spring Boot and OSGi**.

**Definitions:**
- *Contract-linked lead:* a lead referenced by `trigger_contract.lead_id`.
- *New conversion:* a contract created from a WON lead through SP7; the lead is already WON when linked.
- *Legacy record:* a contract-linked lead whose `pipeline_stage` is not `WON`. Migration 001 set every existing lead to NEW, so pre-pipeline contracts appear like this.

| ID | Rule |
|---|---|
| CL-1 | A contract-linked lead cannot be marked LOST, whatever its current stage. Message: "A lead linked to a contract cannot be marked LOST." |
| CL-2 | A contract-linked lead cannot have an ordinary stage transition (SP2). A request for its current stage changes nothing and writes no history. Message: "A lead linked to a contract cannot change pipeline stage." |
| CL-3 | Only a WON lead can be converted. After conversion it stays WON, because CL-1 and CL-2 block every way out. |
| CL-4 | The application never changes a legacy record's stage automatically: not at startup, not in the score refresh, not in migrations, not in tests. |
| CL-5 | Legacy records are found only with `database/diagnostics/Q1-legacy-contract-linked-leads.sql` (read-only). |
| CL-6 | Any data correction follows `database/reconciliation/README.md`: data-owner review, backup, and explicit approval. |
| CL-7 | The UI shows "Contract linked" and hides the move/LOST controls. Legacy records also show "Legacy stage — pending data-owner review". The server enforces CL-1 and CL-2 whatever the UI shows. |
| CL-8 | **OPEN — decision G7, not yet approved.** May a *legacy* record be marked WON through the outcome control? Recommended: **no** (locked until reconciliation). Alternative: allow it, with a history entry (the current Spring behaviour). |

**Spring Boot status (Phase 4.5, uncommitted on `feature/sales-pipeline`):**

| Rule | Spring Boot behaviour | Tests |
|---|---|---|
| CL-1 | LOST is refused for every contract-linked lead, whatever its stage, with the CL-1 message | T9a, T9d (`PipelineServiceImplTest`) |
| CL-2 | Every ordinary move is refused with the CL-2 message; a current-stage request is checked first and changes nothing | T5a, T5b, T5c |
| CL-3 | Conversion only from WON (`ContractServiceImpl`, unchanged) | SP7 tests (`ContractServiceImplTest`, `ContractControllerConversionTest`) |
| CL-4 | No code changes stages automatically (scoring and the scheduler only write scores) | Not automated yet (LEG-1 needs a real test database) |
| CL-7 | Board and lead details show "Contract linked" and, for non-WON leads, "Legacy stage — pending data-owner review"; board move controls hidden; details outcome controls hidden | LEG-2 (`PipelineControllerSecurityTest`, `LeadDetailsScoreDisplayTest`) |
| CL-8 | **Unchanged, pending G7:** the service still allows a legacy lead to be marked WON (the UI does not offer the control) | T9c records the current behaviour |

## SP8 — Sales forecast (M2-UC06): missing data requirement

**What the report says:** "Precondition: Scored leads with estimated values exist. Manager selects a period; system sums estimated value weighted by score. Alternative: No data → zero forecast." Test TC2.4: "Forecast a period with no leads → Forecast is zero."

**What the code has** (from inspecting `Lead.java`, `Contract.java` and `schema.sql`):
- `Lead` / `trigger_lead` has **no** estimated-value, amount or expected-close-date field. Its only date is `created_at`.
- `Contract` / `trigger_contract` has `amount`. The entity declares `precision = 10, scale = 2`, but the database column is `decimal(10,0)` (an inherited mismatch). A contract exists only *after* a lead is won and converted, so it cannot provide a value for open leads.
- **Conclusion:** the forecast cannot be implemented as written without a new data field. **No source field is invented here.**

**Proposed decision G12 (needs group approval):**

| Question | Option A (recommended) | Option B | Option C |
|---|---|---|---|
| Value source | New nullable `trigger_lead.estimated_value DECIMAL(12,2)` (migration 005), entered on the lead form | Linked contract `amount` | Drop the weighting by value (count only) |
| Period basis | New nullable `trigger_lead.expected_close_date DATE` (migration 005) | Existing `created_at` | — |
| Leads included | Open stages: NEW, QUALIFIED, PROPOSAL, NEGOTIATION | All non-LOST | — |
| Formula | Σ `estimated_value × lead_score / 100`; leads with no value contribute 0 | — | — |

Notes:
- Option B is not a forecast: amounts exist only for leads already won.
- Option C changes the report's requirement and would need the report to be updated.
- Option A adds two columns. The schema change would go through a numbered migration plus the canonical schema update, in a reviewed PR, applied manually to the `_dev` and `_test` databases only.
- Whether WON leads are shown separately as "closed value" is part of G12.

Planned tests: SP8-T1 (no leads → 0, TC2.4), SP8-T2 (weighting), SP8-T3 (period filter), SP8-T4 (manager only), SP8-T5 (lead with no value contributes 0).

## Implementation mapping

| Concern | Spring Boot | OSGi (planned) |
|---|---|---|
| Components | `@Service PipelineServiceImpl`, `LeadScoringServiceImpl`, `ContractServiceImpl`, constructor injection | DS `@Component PipelineServiceImpl`, `ScoringServiceImpl`, `ForecastServiceImpl` with `@Reference` |
| Persistence | Spring Data JPA (`LeadRepository.findByLeadIdForUpdate` with `PESSIMISTIC_WRITE`) | JDBC DAOs; `SELECT … FOR UPDATE` inside `TransactionRunner` |
| Authorization | Spring Security roles plus a service-level check | `AuthFilter` (role) plus the same service-level check using `CurrentUser` |
| Interface | Thymeleaf: `/employee/pipeline`, `/employee/pipeline/move/{id}`, `/employee/pipeline/outcome/{id}`, lead details, contract create `?leadId=` | HTTP Whiteboard servlets on the same paths; templates in the `web` bundle |
| Scheduling | `LeadScoreRefreshScheduler` (`SmartLifecycle`) | DS component starting and stopping its executor in `@Activate`/`@Deactivate`; `crm.scoring` configuration |
| Cross-module | Conversion uses the M4 contract service | The pipeline bundle uses the M4 contract bundle's exported API |

## Shared test cases

| Area | Test cases |
|---|---|
| SP1 | T1 manager sees all; T2 employee sees own; T3 page past the end shows last page; T4 empty stages shown |
| SP2 | T1 valid move plus history; T2 WON/LOST refused; T3 other employee's lead refused; T4 same stage writes no history; T5a/T5b/T5c contract-linked (see below); T6 leaving LOST clears the reason; T7 unknown stage refused |
| SP3 | T1–T8 (from the existing `PipelineServiceImplTest`); T9a–T9d contract-linked |
| SP4 | T1 order; T2 unrelated actions excluded; T3 authorization |
| SP5 | The 28 existing scoring cases as a shared table of inputs and expected scores |
| SP6 | T1 each trigger; T2 midnight delay; T3 backoff sequence; T4 customer change against a real test database |
| SP7 | T1 conversion pre-fills the form; T2 not-WON refused; T3 repeated conversion returns the same contract; T4 not permitted; T5 contract customer = lead customer; T6 converted lead cannot be moved or marked LOST |
| SP8 | T1–T5 (after G12) |
| Legacy | LEG-1 startup and full refresh leave legacy stages unchanged; LEG-2 legacy label shown with no controls |

Contract-linked test cases in detail:
- T5a: a legacy NEW lead with a contract cannot be moved.
- T5b: a converted WON lead cannot be moved.
- T5c: a request for the current stage changes nothing and writes no history.
- T9a: a legacy lead cannot be marked LOST.
- T9b: a converted lead cannot be marked LOST.
- T9c: marking a legacy lead WON follows G7.
- T9d: a refused request leaves the database unchanged.

## Proposed corrections (approval pending)

IDs SPF-1…SPF-3. They are called SPF rather than P so they are not confused with the OSGi proof-of-concept tasks P1–P10.

- SPF-1: editing a lead preserves `lost_reason` (audit D1).
- SPF-2: CL-1 and CL-2 as above, plus the CL-7 labels (audit issue 5).
- SPF-3: detect customer phone/email changes by comparing the old values before saving (audit N4). This changes `CustomerServiceImpl`, an M1 file, so it is agreed with the M1 owner first.

Scope for the module owner: `my-sales-pipeline-scope.md`.
