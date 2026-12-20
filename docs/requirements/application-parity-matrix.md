# Application parity matrix — Spring Boot ↔ OSGi

Status as of the Phase 4.4 documentation work (branch `docs/phase-4-module-requirements`, based on
commit `6ff5b8f`). Use-case IDs come from [`use-case-catalogue.md`](use-case-catalogue.md).

## How the statuses were determined

| Status | Meaning |
|---|---|
| IMPLEMENTED | Code for the complete flow exists and was inspected. For tests: automated tests exist and passed in the last recorded run. |
| PARTIALLY IMPLEMENTED | Some of the flow or rules exist; the gap is named in "Outstanding work". |
| NOT IMPLEMENTED | No code exists (verified by source search, not assumed from the report). |
| NOT VERIFIED | Code exists but cannot be exercised without external setup (e.g. Google credentials), or behaviour was not checked. |

Evidence:
- **Spring Boot:** static inspection of `spring-boot-app/src` (Phase 4.1 audit plus Phase 4.4 keyword search for segment, duplicate, CSV, audit, SLA, survey, knowledge, approval, version, renewal, campaign, tracking and forecast: no matching implementation found).
- **Tests:** the last Spring run was 117 tests, all passing (`mvn -o clean test`, Phase 4.3, 2026-12-21). The inherited CRM has **no** automated tests.
- **OSGi:** `osgi-app/` is a skeleton with **no bundles**. `examples/osgi-pipeline-demo/` is a standalone example with sample data and is **not** part of the CRM, so every OSGi status is **NOT IMPLEMENTED**.
- "Known defects" refers to the Phase 4.1 audit findings (S1–S5, D1–D7) listed in `decision-register.md`.

---

## M1 — Customer and User Management (Denise Koh Wei Sin)

| ID | Existing CRM functionality | Proposed change | Spring Boot | OSGi | Spring tests | OSGi tests | Outstanding work |
|---|---|---|---|---|---|---|---|
| M1-UC01 Segment customers | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Data model (segment, criteria); both implementations; tests (TC1.1) |
| M1-UC02 Detect duplicates | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Matching rule (same email or phone); both implementations |
| M1-UC03 Merge duplicates | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | List of linked records; transactional merge; tests (TC1.2, IT3) |
| M1-UC04 Import CSV | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | CSV format; row validation; tests (TC1.3) |
| M1-UC05 Export CSV | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Both implementations |
| M1-UC06 Audit log | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Define recorded actions; storage; manager-only access (TC1.4) |
| M1-UC07 Credential login | Form login (employee and customer chains), BCrypt | Existing | IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | OSGi login (PoC P6); tests |
| M1-UC08 Google login | OAuth2 login, scopes stored | Existing | NOT VERIFIED (needs Google credentials) | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Scope pending L1 |
| M1-UC09 Users and roles | Manager list/view/register/update | Existing | IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | OSGi port; tests |
| M1-UC10 Page access | Role-based URL rules; URL list page | Existing | PARTIALLY IMPLEMENTED (save form posts to non-existent `/admin/roles`) | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Clarify intended behaviour; OSGi role checks |
| M1-UC11 Manage customers | List/view/create/delete | Existing | PARTIALLY IMPLEMENTED (no update endpoint) | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Known defects S4 (customer profile overwrite), N4 (score hook); OSGi port |
| M1-UC12 Own profile | Employee and customer profile pages | Existing | IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Known defect S4; OSGi port |

## M2 — Sales Pipeline (Shaif Ahmad Bin Tufail Ahmad)

| ID | Existing CRM functionality | Proposed change | Spring Boot | OSGi | Spring tests | OSGi tests | Outstanding work |
|---|---|---|---|---|---|---|---|
| M2-UC01 Lead priority score | None | New | IMPLEMENTED (calculation); refresh PARTIALLY, see below | NOT IMPLEMENTED | IMPLEMENTED (mock-based) | NOT IMPLEMENTED | Fix N4; real-DB test SP6-T4; OSGi port |
| M2-UC02 Pipeline board | Lead status only | Modified | IMPLEMENTED (CL-7 labels added in Phase 4.5) | NOT IMPLEMENTED | IMPLEMENTED | NOT IMPLEMENTED | OSGi PoC (P7) |
| M2-UC03 Move between stages | None | Modified | IMPLEMENTED (CL-2 enforced with the agreed message, Phase 4.5) | NOT IMPLEMENTED | IMPLEMENTED (incl. T5a–T5c) | NOT IMPLEMENTED | OSGi PoC (P7) |
| M2-UC04 WON/LOST with reason | None | New | IMPLEMENTED (CL-1 and D1 fixed in Phase 4.5; CL-8 behaviour unchanged pending G7) | NOT IMPLEMENTED | IMPLEMENTED (incl. T9a, T9c, T9d) | NOT IMPLEMENTED | CL-8 (G7); OSGi port |
| M2-UC05 Convert WON lead | Contract create | New | IMPLEMENTED | NOT IMPLEMENTED | IMPLEMENTED | NOT IMPLEMENTED | OSGi port (needs M4 contract bundle) |
| M2-UC06 Sales forecast | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Data source undefined (G12); both implementations; TC2.4 |
| M2-UC07 Manage leads | Lead CRUD with status, attachments | Existing | IMPLEMENTED (S2, D1, D4, D6, D7, D8 fixed in Phase 4.5) | NOT IMPLEMENTED | PARTIALLY IMPLEMENTED (detail page, update, delete; no create tests) | NOT IMPLEMENTED | Scope of the OSGi port per G14 |
| M2-UC08 Assign lead | Manager assigns; employee self-assigns | Existing | IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | OSGi port |
| M2-UC09 Lead action history | LeadAction log | Existing (extended) | IMPLEMENTED | NOT IMPLEMENTED | IMPLEMENTED (stage history) | NOT IMPLEMENTED | OSGi PoC (P7) |

### Sales Pipeline feature breakdown

| Feature | Use case | Spring Boot | Evidence | OSGi |
|---|---|---|---|---|
| Pipeline board | M2-UC02 | IMPLEMENTED | `PipelineController`, `PipelineServiceImpl.getPipelineBoard`, `PipelineControllerSecurityTest` | NOT IMPLEMENTED |
| Stage movement + history | M2-UC03, M2-UC09 | IMPLEMENTED | `moveLead`, `PipelineServiceImplTest` | NOT IMPLEMENTED |
| Priority score | M2-UC01 | IMPLEMENTED | `LeadScoringServiceImpl`, `LeadScoringPolicy`, `LeadScoringServiceImplTest` (28 cases) | NOT IMPLEMENTED |
| Score refresh | M2-UC01 | PARTIALLY IMPLEMENTED | Lead/LeadAction hooks and `LeadScoreRefreshScheduler` are implemented and tested; the customer phone/email trigger is probably ineffective with real JPA (N4; tests are mock-only) | NOT IMPLEMENTED |
| WON / LOST | M2-UC04 | IMPLEMENTED | `updateOutcome` validates the reason (1–200 characters) and enforces CL-1 for every contract-linked lead; lead edits keep the reason (D1); `PipelineServiceImplTest`, `LeadControllerSalesPipelineFixesTest`. CL-8 pending G7 | NOT IMPLEMENTED |
| Contract conversion | M2-UC05 | IMPLEMENTED | `ContractServiceImpl.convertWonLead`, unique index, `ContractControllerConversionTest` | NOT IMPLEMENTED |
| Sales forecast | M2-UC06 | NOT IMPLEMENTED | No forecast code; no estimated-value field on `Lead` | NOT IMPLEMENTED |

## M3 — Customer Support (Shahir Izzat Danial Bin Mohd Aziz Shah)

| ID | Existing CRM functionality | Proposed change | Spring Boot | OSGi | Spring tests | OSGi tests | Outstanding work |
|---|---|---|---|---|---|---|---|
| M3-UC01 Update status (transitions) | Status edited freely within 10 allowed values; no history | Modified | PARTIALLY IMPLEMENTED (no transition check, no status history) | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Transition table; history; TC3.1 |
| M3-UC02 SLA deadline | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Data model; priority rule |
| M3-UC03 Auto-escalate | `escalated` status exists; no scheduler | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Scheduler; notification (G13); TC3.2 |
| M3-UC04 Satisfaction survey | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Data model; one per ticket; TC3.3 |
| M3-UC05 Knowledge base search | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Article maintenance undefined; TC3.4 |
| M3-UC06 Manage tickets | Ticket CRUD incl. priority/status | Existing | IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Customer-portal ticket ownership defect (S1); OSGi port |
| M3-UC07 Assign ticket | Manager assigns | Existing | IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | OSGi port |
| M3-UC08 Ticket email notifications | Gmail API for Google-logged-in users | Existing | NOT VERIFIED (needs Google) | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Depends on L1/G13 |

## M4 — Contract Management (Xie Jia)

| ID | Existing CRM functionality | Proposed change | Spring Boot | OSGi | Spring tests | OSGi tests | Outstanding work |
|---|---|---|---|---|---|---|---|
| M4-UC01 Submit for approval | Statuses: expired, canceled, archived, active | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | New status values; TC4.1 |
| M4-UC02 Approve / reject | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Reason required; TC4.2 |
| M4-UC03 Version history | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Version storage; TC4.3 |
| M4-UC04 Renewal/expiry alerts | `ContractExpirationChecker` runs only when a detail page is viewed; changes status in memory only | Modified | PARTIALLY IMPLEMENTED (defective inherited checker) | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Real scheduler; send-once rule; G13; TC4.4 |
| M4-UC05 Contract value report | `amount` field exists | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Period basis; totals by status |
| M4-UC06 Manage contracts | Contract CRUD | Existing | IMPLEMENTED | NOT IMPLEMENTED | PARTIALLY IMPLEMENTED (conversion path only) | NOT IMPLEMENTED | Known defects S3, S5, D2; OSGi port |
| M4-UC07 Attach files | DB attachments; optional Drive | Existing | IMPLEMENTED (DB); Drive NOT VERIFIED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Drive pending L1 |
| M4-UC08 Customer views contracts | Customer portal list/detail | Existing | IMPLEMENTED (ownership defect S1) | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Fix S1; OSGi port |

## M5 — Marketing Campaign (Tan Yi Tong)

| ID | Existing CRM functionality | Proposed change | Spring Boot | OSGi | Spring tests | OSGi tests | Outstanding work |
|---|---|---|---|---|---|---|---|
| M5-UC01 Create campaign | None (the README's "campaigns" are not implemented) | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Depends on M1-UC01; TC5.1 |
| M5-UC02 Schedule campaign | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | TC5.2 |
| M5-UC03 Send scheduled | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Scheduler; G13; TC5.3 |
| M5-UC04 Record open/click | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Tracking endpoints; demo reachability; TC5.4 |
| M5-UC05 View results | None | New | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Totals and rates |
| M5-UC06 Email templates | CRUD with Unlayer builder | Existing | IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | OSGi port (Unlayer is front-end JS) |

## X — Inherited, no module owner (G11)

| ID | Existing CRM functionality | Spring Boot | OSGi | Spring tests | OSGi tests | Outstanding work |
|---|---|---|---|---|---|---|
| X-UC01 Gmail | Send, drafts, labels, delete | NOT VERIFIED (needs Google) | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | **PENDING LECTURER CONFIRMATION (L1)**; owner (G11) |
| X-UC02 Google Drive | Files and folders, share | NOT VERIFIED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | **PENDING L1**; owner |
| X-UC03 Google Calendar | Meetings | NOT VERIFIED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | **PENDING L1**; owner |
| X-UC04 Google consent settings | Grant/revoke scopes | NOT VERIFIED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | **PENDING L1**; owner |
| X-UC05 Email notification settings | Per-field toggles and templates | IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Owner (G11) |
| X-UC06 Customer portal (tickets/leads) | List and details | IMPLEMENTED (ownership defect S1) | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Fix S1; owner |
| X-UC07 Dashboard + weather | Counts, recent items; weather API | IMPLEMENTED (dashboard); weather NOT VERIFIED (needs API key) | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Weather **PENDING L2**; owner |
| X-UC08 Account setup | Register, set/change password | IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | NOT IMPLEMENTED | Owner (suggested M1) |

## Summary

| Module | Use cases | Spring IMPLEMENTED | Spring PARTIAL | Spring NOT IMPLEMENTED | Spring NOT VERIFIED | OSGi IMPLEMENTED |
|---|---|---|---|---|---|---|
| M1 | 12 | 3 | 2 | 6 | 1 | 0 |
| M2 | 9 | 8 | 0 | 1 | 0 | 0 |
| M3 | 8 | 2 | 1 | 4 | 1 | 0 |
| M4 | 8 | 3 | 1 | 4 | 0 | 0 |
| M5 | 6 | 1 | 0 | 5 | 0 | 0 |
| X | 8 | 4 | 0 | 0 | 4 | 0 |
| **Total** | **51** | **21** | **4** | **20** | **6** | **0** |

M2-UC01 counts as IMPLEMENTED (the score calculation). Its refresh gap is tracked in the feature breakdown.
