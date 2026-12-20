# Implementation roadmap (group level)

**Status on 2026-12-21:**
- The Spring Boot app is inherited and includes Sales Pipeline phases 1–3.
- The OSGi app is not started; only placeholder folders exist.
- The module allocation comes from the group report and is still to be confirmed (G14).

This is the **group** roadmap. Each member implements **only their own module**, in both applications. Shared infrastructure is owned by the group (G15). Per-member plans:
- M2 Sales Pipeline: `my-sales-pipeline-scope.md`.
- Other modules: each owner adds their own file using the template in `module-allocation.md`.

Each milestone ends with a review. Nothing is merged into `master` without approval.

| # | Milestone | Owner | Content | Exit criteria | Depends on |
|---|---|---|---|---|---|
| R0 | Repository and requirements | Done (restructure + Phase 4.4 docs) | `chore/repo-restructure`; `docs/phase-4-module-requirements` | Reviewed | — |
| R1a | Shared OSGi infrastructure | **Group (G15)** | Felix launcher, persistence (DataSource, TransactionRunner, `crm` refused), security (login, roles, CSRF, `CurrentUser`), web (TemplateRenderer), Configuration Admin, seed data, integration-test harness | `osgi-proof-of-concept.md` shared tasks and criteria | G2, G3, G4, G15; `crm_osgi_test` created by its owner |
| R1b | OSGi Sales Pipeline first slice | M2 (Shaif) | `pipeline` bundle: board (M2-UC02), move (M2-UC03 incl. CL-2), history (M2-UC09), CL-7 labels, tests. Developed against labelled test doubles until R1a is available | `osgi-proof-of-concept.md` M2 tasks and criteria | R1a for the end-to-end criteria |
| R2 | Sales Pipeline complete in OSGi | M2 (Shaif) | M2-UC01 scoring + refresh, M2-UC04 outcome, M2-UC05 conversion via the agreed M4 interface | Shared SP tests pass in both apps | R1a, R1b; G7; M4 API (IT2) |
| R3 | Sales Pipeline corrections in both apps | M2 (Shaif) | SPF-1 (D1), SPF-2 (CL-1, CL-2 message, CL-7), SPF-3 (N4, agreed with M1), CL-8 per G7 | SP2/SP3/SP6 tests incl. T5a–c, T9a–d, SP6-T4 | G7, G9 |
| R4 | Sales forecast (M2-UC06) in both apps | M2 (Shaif) | Data source per G12 (migration 005 if option A, applied manually to the `_dev`/`_test` databases only) | SP8-T1…T5 | **G12** |
| R5 | Inherited base functions in OSGi | Each module owner for the functions in their module; X-UC functions per G11 | Customer, user, lead, ticket and contract data access and screens needed by each module | Inherited use cases ported (parity matrix) | R1a, G11, G14 |
| R6 | Modules M1, M3, M4, M5 | **Each module's owner** (Denise, Shahir, Xie Jia, Tan Yi Tong) | Each member implements their own module in both apps, using `module-allocation.md` and the catalogue | Each module's use cases IMPLEMENTED in both columns of the parity matrix, with tests | G13 (email), G11, G14 |
| R7 | Integration | Owners of both sides of each dependency | IT1 (M5→M1 segment), IT2 (M2→M4), IT3 (M1 merge) in both apps | Integration tests (report 8.6) | R2, R6 |
| R8 | Inherited security and data fixes | Owner of the affected module (see "Known inherited defects" in `decision-register.md`) | S1–S5, D2, D4, D6, D7 in both apps (G9) | Regression tests | G9 |
| R9 | Google / weather | Per G11, after the lecturer answers | According to L1/L2 | Per L1/L2 | **L1, L2** |
| R10 | UML, report and demonstration | Group for the shared parts; each member for their own module section | Use-case diagrams, component diagrams for both apps, real code excerpts, test results with evidence, section 9 demo, comparison, conclusion (`report-corrections.md`) | Report reviewed by the group | R1–R9 |

Rules for every milestone:
- Work on a feature branch.
- No commit, push or merge without approval.
- Never use the database `crm`.
- Never run migrations or destructive SQL automatically.
- Record test results only from real runs.
- Do not modify another member's module without their agreement.
