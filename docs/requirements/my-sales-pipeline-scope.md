# My scope: Module 2 — Sales Pipeline

**Student:** Shaif Ahmad Bin Tufail Ahmad (24067901). **Development branch:** `feature/sales-pipeline`.

## 1. Responsibility

I am responsible for **Module 2, Sales Pipeline, only**, implemented in **both** component models (Spring Boot and OSGi). My work covers:
- its business rules, tests and database requirements;
- its UML diagrams;
- my section of the report and my part of the live demonstration.

I do **not** implement:
- Module 1 (Denise Koh Wei Sin), Module 3 (Shahir Izzat Danial Bin Mohd Aziz Shah), Module 4 (Xie Jia) or Module 5 (Tan Yi Tong);
- the shared OSGi infrastructure, which the group owns (section 5);
- the inherited functions that have no module owner (X-UC01…X-UC08, decision G11).

The group-wide documents stay as shared reference material:
- `module-allocation.md`, `use-case-catalogue.md`, `application-parity-matrix.md`;
- `dual-application-architecture.md`, `decision-register.md`, `report-corrections.md`, `implementation-roadmap.md`;
- `database/`.

The module allocation is still provisional until the group confirms it (G14).

**Detailed rules:** `sales-pipeline-parity.md` (SP1–SP8, CL-1…CL-8, test IDs). That document is the specification; this file only sets out the scope.

## 2. Completed Spring Boot work to preserve (Phases 1–3)

Inspected in `spring-boot-app/` (commits `1b768c2`, `4f5de94`). None of it may be removed or rewritten without approval.

| Phase | Functionality | Main source files (`src/main/java/site/easy/to/build/crm/`) |
|---|---|---|
| 1 | Board with six stages (`PipelineStage`: NEW, QUALIFIED, PROPOSAL, NEGOTIATION, WON, LOST) | `controller/PipelineController` (`/employee/pipeline`), `service/pipeline/PipelineService(Impl)`, `PipelineBoard`, `templates/pipeline/board.html` |
| 1 | Role-based visibility: a manager sees all leads, an employee sees assigned leads only | `PipelineServiceImpl` |
| 1 | Stage transitions with locking; stage history | `PipelineController` `POST /move/{leadId}`; `LeadRepository.findByLeadIdForUpdate`; `LeadActionRepository` |
| 2 | Lead priority score and its scoring policy | `service/lead/scoring/LeadScoringPolicy`, `LeadScoringService(Impl)`, `LeadScoringConfiguration` |
| 2 | Automatic recalculation | Hooks in `LeadServiceImpl`, `LeadActionServiceImpl`, `CustomerServiceImpl` |
| 2 | Batch refresh (100 leads per batch) and scheduled refresh (at startup, then at midnight, with backoff) | `LeadScoringServiceImpl.refreshAllScores`, `LeadScoreRefreshScheduler` (`SmartLifecycle`) |
| 3 | WON/LOST outcomes, lost-reason validation, outcome history | `PipelineController` `POST /outcome/{leadId}`, `controller/dto/LeadOutcomeRequest`, `PipelineServiceImpl.updateOutcome` |
| 3 | Contract conversion with duplicate prevention | `ContractController` `GET/POST /create?leadId=`, `ContractService.findWonLeadForConversion`, `convertWonLead`, `findByLeadId`; unique key `uk_trigger_contract_lead_id` (migration 004) |
| 1–3 | Database changes | `database/migrations/001`–`004` (already applied manually to the original database; never re-run automatically) |

Existing Sales Pipeline tests (number of test methods per class; parameterized tests run more cases):

| Test class | Methods |
|---|---|
| `PipelineServiceImplTest` | 23 |
| `PipelineControllerSecurityTest` | 10 |
| `LeadScoringServiceImplTest` | 16 |
| `LeadScoringRecalculationHooksTest` | 7 |
| `LeadScoreRefreshSchedulerTest` | 6 |
| `CustomerScoreRefreshTransactionTest` | 3 |
| `ContractControllerConversionTest` | 8 |
| `ContractServiceImplTest` | 6 |
| `LeadDetailsScoreDisplayTest` | 4 |
| `LeadControllerNullableEmployeeTest` | 1 |

All of them passed in the most recent recorded full run: `mvn -o clean test`, 117/117, Phase 4.3, on the restructured tree.

**Files owned by other modules.** Phase 3 added Sales Pipeline code to files in other members' modules:
- M4 (Xie Jia): `ContractController`, `ContractService(Impl)`, `Contract`, `contract/create.html`.
- M1 (Denise Koh Wei Sin): `CustomerServiceImpl`, which contains the score hook.

These additions stay in place. **Any further change to those files is agreed with that file's owner first** (section 6).

## 3. The six use cases (group report, section 5.1, Module 2)

| # | Use case | Spring Boot implementation | OSGi implementation | Tests | Outstanding work | Shared dependencies |
|---|---|---|---|---|---|---|
| 1 | Calculate lead priority score (M2-UC01; SP5, SP6) | IMPLEMENTED: scoring policy, recalculation hooks, batch + scheduled refresh. Customer-change hook probably ineffective under real JPA (N4/D5) | NOT IMPLEMENTED. Planned: `ScoringService` and a refresh component as DS components; executor started and stopped by the DS lifecycle; configuration PID `crm.scoring` | Spring: `LeadScoringServiceImplTest`, `LeadScoringRecalculationHooksTest`, `LeadScoreRefreshSchedulerTest`, `CustomerScoreRefreshTransactionTest` (mock-based). Shared table of 28 scoring cases (SP5) | SPF-3 (N4 fix, touches the M1 file `CustomerServiceImpl`); SP6-T4 against `crm_springboot_test`; OSGi port with the same SP5 cases | DataSource/transactions; Configuration Admin; customer phone/email data (M1 tables); in OSGi, a customer-change notification from M1 |
| 2 | View pipeline board (M2-UC02; SP1) | IMPLEMENTED | NOT IMPLEMENTED. Planned: Whiteboard servlet `/employee/pipeline` in the `pipeline` bundle | Spring: `PipelineServiceImplTest`, `PipelineControllerSecurityTest`. Shared: SP1-T1…T4 | CL-7 labels ("Contract linked", legacy label, hidden controls); OSGi port | Authentication + `CurrentUser`; template rendering; DataSource |
| 3 | Move leads between pipeline stages (M2-UC03; SP2, SP4) | IMPLEMENTED (CL-2 enforced; message wording out of date) | NOT IMPLEMENTED. Planned: `POST /employee/pipeline/move/{id}`, `SELECT … FOR UPDATE`, history row in the same transaction | Spring: `PipelineServiceImplTest`. Shared: SP2-T1…T7 incl. T5a–T5c, SP4-T1…T3 | CL-2 message; CL-7; OSGi port | Transactions; CSRF in `AuthFilter`; M4 "lead has contract" query |
| 4 | Mark leads as WON or LOST (M2-UC04; SP3) | PARTIALLY IMPLEMENTED: outcomes, lost-reason validation and history exist. Gaps: CL-1 (LOST is blocked only when the lead is already WON); D1 (lead edit erases `lost_reason`) | NOT IMPLEMENTED | Spring: `PipelineServiceImplTest` (current rules). Shared: SP3-T1…T8, T9a–T9d | SPF-1 (D1), SPF-2 (CL-1), CL-8 after **G7**; OSGi port | As for use case 3; M4 "lead has contract" query |
| 5 | Convert a WON lead into a contract (M2-UC05; SP7) | IMPLEMENTED (pre-filled form; duplicate prevention by locking and the unique index) | NOT IMPLEMENTED | Spring: `ContractControllerConversionTest`, `ContractServiceImplTest`. Shared: SP7-T1…T6 | Check D2 (contract customer must equal lead customer); OSGi port through an agreed M4 interface | **M4 Contract Management (Xie Jia)**: contract creation and lookup by lead |
| 6 | View sales forecast report (M2-UC06; SP8) | **NOT IMPLEMENTED** | **NOT IMPLEMENTED** | None yet. Planned: SP8-T1…T5 (T1 = report TC2.4) | Blocked by **G12**: no estimated-value or close-date field exists. Then a migration (if option A), the service, the page, and tests in both apps | DataSource; the authorization role "manager"; the G12 schema change goes through the shared `database/` process |

**Other parts of M2.** The report also lists existing lead management (M2-UC07), lead assignment (M2-UC08) and the lead action log (M2-UC09) under Module 2 ("Existing use cases"). The OSGi `pipeline` bundle needs at least read access to leads and their history. How much of the lead CRUD screens I must port to OSGi is part of **G14** (confirmation of the task distribution). Until then it is tracked here as a dependency, not as committed scope.

## 4. Database requirements (Sales Pipeline)

- Uses these columns: `trigger_lead.pipeline_stage`, `lead_score`, `score_updated_at`, `lost_reason`; `lead_action`; and `trigger_contract.lead_id` with the unique key `uk_trigger_contract_lead_id`.
- Schema changes go only through a numbered migration plus the canonical `database/schema/schema.sql`, in a reviewed PR.
- Migrations are applied manually, to the `_dev`/`_test` databases only. The database `crm` is never used.
- Forecast columns (G12 option A) are proposed, not approved.
- Legacy contract-linked leads: read-only diagnostic Q1 only. No automatic update (CL-4); any reconciliation follows CL-6.

## 5. Shared infrastructure I depend on (group-owned)

I do **not** build competing versions of these. I document what the Sales Pipeline needs, agree the interfaces with the group, and use the shared components once they exist. Owner: to be agreed by the group (decision **G15**); the group leader is not yet named (G14).

| Shared component | What Sales Pipeline needs (proposed interface) | Used by |
|---|---|---|
| Felix launcher + runtime (`osgi-app/launcher`) | Install and start the `pipeline` bundle; FileInstall for `crm.pipeline.cfg` and `crm.scoring.cfg` | All modules |
| Persistence (`osgi-app/persistence`) | A `javax.sql.DataSource` service; `TransactionRunner.inTransaction(Function<Connection,T>)`; refuses `crm` | All modules |
| Security (`osgi-app/security`) | `AuthService`; `CurrentUser(id, username, roles)` taken from the request; an `AuthFilter` enforcing role and CSRF on `/employee/**` | All modules |
| Web (`osgi-app/web`) | `TemplateRenderer.render(template, model, response)`; shared layout and static resources | All modules |
| HTTP Whiteboard (Felix HTTP Jetty) | Servlet registration by service properties | All modules |
| Configuration Admin | PIDs `crm.datasource` (shared), `crm.pipeline`, `crm.scoring` (mine) | All modules |
| Seed data (`database/seed`) | Users for each role; leads in every stage; one converted WON lead; one legacy contract-linked lead | All modules |
| Integration-test harness (`osgi-app/integration-tests`) | Start Felix against `crm_osgi_test` only | All modules |

**Temporary test doubles.** Until the shared components exist, the `pipeline` bundle may be developed against **minimal test doubles inside its own test code** (for example an in-memory `CurrentUser` or a test `DataSource` pointing at `crm_osgi_test`). They must:
- be clearly labelled as temporary;
- never be registered in the real launcher;
- never be presented as the shared infrastructure.

**Blockers:** G15 (infrastructure owner and interfaces); G2/G3/G4 (database, JDBC, DS + Whiteboard approvals); the `crm_osgi_test` database (created by its owner, never by me automatically).

## 6. Dependencies on other modules (coordination, not ownership)

| Other module | Owner | What Sales Pipeline uses | How |
|---|---|---|---|
| M4 Contract Management | Xie Jia | Create a contract from a WON lead; find a contract by lead id; "does this lead have a contract" (CL-1, CL-2, SP7) | Spring: the `ContractService` methods added in Phase 3 (`findWonLeadForConversion`, `convertWonLead`, `findByLeadId`, `hasContractForLead`). OSGi: a `ContractService` in M4's `api` package, interface to be agreed with Xie Jia (IT2). Changes to M4 files are agreed with her first |
| M1 Customer and User Management | Denise Koh Wei Sin | Customer phone/email for scoring; notification when a customer changes (SP6); users and roles for visibility | Spring: the existing hook in `CustomerServiceImpl` (fix SPF-3 is agreed with Denise first). OSGi: an event or service from M1, to be agreed. A customer merge (M1-UC03, IT3) must re-point leads |
| M3, M5 | Shahir Izzat Danial, Tan Yi Tong | None | — |

## 7. My development sequence

1. Review and fix existing Spring Boot Sales Pipeline issues: SPF-1 (D1), SPF-2 (CL-1, CL-2 message, CL-7), SPF-3 (N4, with M1's agreement), CL-8 after G7, and the lead-level defects in my module (S2, D4, D6, D7; D2 together with M4).
2. Verify and complete the Sales Pipeline functionality in Spring Boot. This includes SP6-T4 against `crm_springboot_test`.
3. Implement the Sales Pipeline in OSGi: the `pipeline` bundle (first slice: board, move, history), then scoring, outcomes and conversion, using the shared infrastructure (section 5).
4. Implement the Sales Forecast Report in both apps, after G12.
5. Complete the tests in both versions (shared IDs in `sales-pipeline-parity.md`).
6. Verify functional parity; update the M2 rows of `application-parity-matrix.md` using evidence only.
7. Prepare my Sales Pipeline UML diagrams: use-case diagram, plus the M2 part of the Spring and OSGi component diagrams (`docs/uml/`).
8. Prepare my report section, including the M2 items in `report-corrections.md` (RC6, RC12).
9. Prepare my live demonstration (about 5 minutes, both apps).

## 8. Responsibility checklist

- [x] Phase 1 board, stages, visibility, transitions and history (Spring Boot)
- [x] Phase 2 score, policy, recalculation, batch and scheduled refresh (Spring Boot)
- [x] Phase 3 WON/LOST, lost-reason validation, outcome history, conversion, duplicate prevention (Spring Boot)
- [x] Spring fixes SPF-1 (D1), SPF-2 (CL-1, CL-2 message, CL-7), S2, D4, D6, D7, D8 (Phase 4.5, 137/137 unit and web-slice tests)
- [ ] SPF-3 (N4, needs M1 agreement); D2 on the contract-update path (needs M4 agreement); CL-8 (G7)
- [ ] SP6-T4 real-database test (`crm_springboot_test`)
- [ ] OSGi `pipeline` bundle: UC2 board, UC3 move + history
- [ ] OSGi: UC1 scoring + refresh, UC4 outcomes, UC5 conversion (via the M4 interface)
- [ ] UC6 sales forecast in Spring Boot and OSGi (after G12)
- [ ] Shared SP test IDs passing in both apps, with evidence in `test-evidence/`
- [ ] M2 parity rows updated
- [ ] M2 UML diagrams
- [ ] My report section
- [ ] My live demonstration
