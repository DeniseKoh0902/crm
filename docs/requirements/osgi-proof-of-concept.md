# OSGi proof of concept — first vertical slice (planned, not implemented)

**Goal:** show that Apache Felix, Declarative Services, HTTP Whiteboard, Configuration Admin, JDBC and login work together on a real Sales Pipeline workflow: open the board → load leads from the database → move a lead → save its history → view the result. It is built as the first slice of `osgi-app/`, using the final bundle names.

**Ownership.**
- The slice needs both **shared infrastructure**, owned by the group (owner and interfaces: decision G15), and the **M2 `pipeline` bundle** (Shaif).
- The M2 owner does not build competing infrastructure.
- Until the shared bundles exist, the `pipeline` bundle is developed and unit-tested against **temporary, clearly labelled test doubles in its own test code**. Those doubles are not the shared infrastructure and are never installed in the real launcher.
- The required interfaces are listed in `my-sales-pipeline-scope.md`, section 5.

## Tasks

| # | Task | Owner | Done when |
|---|---|---|---|
| P1 | `osgi-app` parent POM: pin Felix SCR, Configuration Admin, FileInstall, HTTP Jetty + Whiteboard, Log, Gogo, MySQL driver | Group (G15) | Dependencies resolve |
| P2 | `launcher`: bundle list, `config/`, Gogo shell | Group (G15) | Felix starts; `lb` lists bundles |
| P3 | `persistence`: `DataSourceComponent` (configuration required, `crm` refused), `TransactionRunner` | Group (G15) | AC4, AC12 |
| P4 | Seed script for `crm_osgi_dev` / `crm_osgi_test` (incl. a converted WON lead and a legacy NEW contract-linked lead) | Group (G15); M2 supplies the pipeline rows | Seed loads into the test DB |
| P5 | `web`: embedded Thymeleaf, `TemplateRenderer`, static resources (decision point for the plain-HTML fallback) | Group (G15) | A test page renders |
| P6 | `security`: user store, BCrypt, login/logout, `AuthFilter` (role + CSRF), `CurrentUser` | Group (G15); user/role functions belong to M1 | AC5 |
| P7 | `pipeline`: API, DAO, service (SP1, SP2 incl. CL-2, SP4), board/move servlets, CL-7 labels | **M2 (Shaif)** | AC6–AC9, AC14 |
| P8 | `pipeline-summary`: optional dynamic reference (demonstrates OSGi dynamics) | **M2 (Shaif)** | AC10 |
| P9 | Integration-test harness against `crm_osgi_test` (group); unit tests for the pipeline service rules and pipeline integration tests (M2) | Group + M2 | AC11, AC13 |
| P10 | Demo script and recorded evidence for the pipeline slice | **M2 (Shaif)** | AC16 |

## Acceptance criteria

The "Needs" column shows which shared infrastructure must exist before the criterion can be checked end to end.

| ID | Criterion | Needs |
|---|---|---|
| AC1 | `mvn -f osgi-app/pom.xml verify` passes; no bundle imports `org.springframework.*` | P1 |
| AC2 | Launcher starts; all bundles ACTIVE; `scr:list` shows all components satisfied | P2 |
| AC3 | Each module bundle exports only its `api` package | — |
| AC4 | Without the datasource configuration the board is not registered (404); adding the `.cfg` makes it available without a restart; changing `page.size` takes effect immediately | P2, P3 |
| AC5 | Seeded users log in with the same BCrypt hashes as the Spring app; a wrong password is refused; anonymous → `/login`; customer → 403 on `/employee/pipeline` | P4, P6 |
| AC6 | Manager sees all leads, employee only assigned ones; six columns; contents match the database rows | P3, P6 |
| AC7 | An employee moves their own non-contract-linked lead NEW→QUALIFIED; the stage is updated; exactly one `lead_action` row with text identical to Spring's; the board reflects it | P3, P6 |
| AC8 | Refused with no database change: move to WON/LOST, another employee's lead (403), unknown stage, missing or invalid CSRF token. A same-stage move is a no-op | P3, P6 |
| AC9 | Stage history visible, ordered by time then id | P3 |
| AC10 | Stopping/starting `persistence` (mandatory) and `pipeline-summary` (optional) behaves as designed without a framework restart | P2, P3 |
| AC11 | A failure to write history rolls back the stage update | P3 |
| AC12 | The app and tests refuse a database named `crm`; all tests use `crm_osgi_test` | P3, P9 |
| AC13 | Unit and integration tests cover all automated criteria | P9 |
| AC14 | Contract-linked leads: moves of the converted WON lead and the legacy NEW lead are refused with the CL-2 message and no database change (T5a, T5b); a current-stage request writes no history (T5c); "Contract linked" label, no move controls; the legacy lead also shows "pending data-owner review" (LEG-2) | P3, P4 |
| AC15 | After startup, a bundle restart and the test run, the legacy lead's `pipeline_stage` is still `NEW` (LEG-1, CL-4) | P2, P3, P4 |
| AC16 | Demo script of about 5 minutes written and rehearsed | All |

Outcome rules (CL-1, T9a–d) belong to the next slice (SP3), together with the matching Spring fix (SPF-2).
