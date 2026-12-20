# OSGi proof of concept — first vertical slice (planned, not implemented)

Goal: prove Apache Felix + Declarative Services + HTTP Whiteboard + Configuration Admin + JDBC +
login with a real Sales Pipeline workflow (board → load from DB → move lead → save history → view result).
Built as the first slice of `osgi-app/` with the final bundle names.

## Tasks

| # | Task | Done when |
|---|---|---|
| P1 | `osgi-app` parent POM: pin Felix SCR, Configuration Admin, FileInstall, HTTP Jetty + Whiteboard, Log, Gogo, MySQL driver | Dependencies resolve |
| P2 | `launcher`: bundle list, `config/`, Gogo shell | Felix starts; `lb` lists bundles |
| P3 | `persistence`: `DataSourceComponent` (config required, `crm` refused), `TransactionRunner` | AC4, AC12 |
| P4 | Seed script for `crm_osgi_dev` / `crm_osgi_test` (incl. converted WON lead and legacy NEW contract-linked lead) | Seed loads into the test DB |
| P5 | `web`: embedded Thymeleaf, `TemplateRenderer`, static resources — fallback decision point | A test page renders |
| P6 | `security`: user store, BCrypt, login/logout, `AuthFilter` (role + CSRF) | AC5 |
| P7 | `pipeline`: API, DAO, service (SP1, SP2 incl. CL-2, SP4), board/move servlets, CL-7 labels | AC6–AC9, AC14 |
| P8 | `pipeline-summary`: optional dynamic reference | AC10 |
| P9 | `integration-tests` against `crm_osgi_test`; unit tests for service rules | AC11, AC13 |
| P10 | Demo script and recorded evidence | AC16 |

## Acceptance criteria

| ID | Criterion |
|---|---|
| AC1 | `mvn -f osgi-app/pom.xml verify` passes; no bundle imports `org.springframework.*` |
| AC2 | Launcher starts; all bundles ACTIVE; `scr:list` shows all components satisfied |
| AC3 | Each module bundle exports only its `api` package |
| AC4 | Without datasource config the board is not registered (404); adding the `.cfg` makes it available without restart; changing `page.size` takes effect immediately |
| AC5 | Seeded users log in with the same BCrypt hashes as the Spring app; wrong password refused; anonymous → `/login`; customer → 403 on `/employee/pipeline` |
| AC6 | Manager sees all, employee only assigned; six columns; contents match DB rows |
| AC7 | Employee moves own non-contract-linked lead NEW→QUALIFIED; stage updated; exactly one `lead_action` row with the Spring-identical text; board reflects it |
| AC8 | Refused with no DB change: move to WON/LOST, another employee's lead (403), unknown stage, missing/invalid CSRF token. Same-stage move is a no-op |
| AC9 | Stage history visible, ordered by time then id |
| AC10 | Stopping/starting `persistence` (mandatory) and `pipeline-summary` (optional) behaves as designed without framework restart |
| AC11 | Failure to write history rolls back the stage update |
| AC12 | App and tests refuse a database named `crm`; all tests use `crm_osgi_test` |
| AC13 | Unit and integration tests cover all automated criteria |
| AC14 | Contract-linked leads: moves of the converted WON lead and the legacy NEW lead are refused with the CL-2 message and no DB change (T5a, T5b); current-stage request writes no history (T5c); "Contract linked" label, no move controls; legacy lead also shows "pending data-owner review" (LEG-2) |
| AC15 | After startup, bundle restart and the test run, the legacy lead's `pipeline_stage` is still `NEW` (LEG-1, CL-4) |
| AC16 | Demo script of about 5 minutes written and rehearsed |

Outcome rules (CL-1, T9a–d) belong to the next slice (SP3) together with the matching Spring fix.
