# Implementation roadmap

**Status on 2026-12-21:**
- The Spring Boot app is inherited and includes the Sales Pipeline phases 1–3.
- The OSGi app is not started (only placeholder folders exist).
- Module allocation comes from the group report (G14: still to be confirmed).

Each milestone ends with a review. Nothing is merged into `master` without approval.

| # | Milestone | Content | Exit criteria | Depends on |
|---|---|---|---|---|
| R0 | Repository and requirements | Repo restructure (done, `chore/repo-restructure`); Phase 4.4 requirements docs (this branch) | Reviewed by the user | — |
| R1 | **OSGi proof of concept: first vertical slice** (next) | Felix launcher, DS, HTTP Whiteboard, JDBC persistence, Configuration Admin, login and roles, M2 board (M2-UC02), move (M2-UC03 incl. CL-2), stage history (M2-UC09), CL-7 labels, automated tests | `osgi-proof-of-concept.md` AC1–AC16 | G2, G3, G4 (approve or accept risk); `crm_osgi_test` created by the user |
| R2 | Sales Pipeline complete in OSGi | M2-UC01 score + refresh, M2-UC04 outcome, M2-UC05 conversion (needs the M4 contract API), M2-UC07/08 lead management | Shared SP tests pass in both apps | R1; G7 |
| R3 | Sales Pipeline corrections in both apps | P1 (D1), P2 (CL-1, CL-2 message, CL-7), P3 (N4), CL-8 per G7 | SP2/SP3/SP6 tests incl. T5a–c, T9a–d, SP6-T4 | G7, G9 |
| R4 | Sales forecast (M2-UC06) in both apps | Data source per G12 (migration 005 if option A, applied manually to the `_dev`/`_test` databases only) | SP8-T1…T5 | **G12** |
| R5 | Shared infrastructure in OSGi | Customer, user, lead, ticket, contract base data access; inherited CRUD needed by all modules | Inherited use cases ported (see parity matrix) | R1 |
| R6 | Modules M1, M3, M4, M5 | **Each member implements their own module in both apps** (Spring first or in parallel), using `module-allocation.md` and the catalogue | Each module's use cases IMPLEMENTED in both columns of the parity matrix, with tests | G13 (email), G11, G14 |
| R7 | Integration | IT1 (M5→M1 segment), IT2 (M2→M4), IT3 (M1 merge) in both apps | Integration tests (report 8.6) | R2, R6 |
| R8 | Inherited security and data fixes | S1–S5, D2, D4, D6, D7 in both apps (G9) | Regression tests | G9 |
| R9 | Google / weather | According to the lecturer's answers | Per L1/L2 | **L1, L2** |
| R10 | UML, report and demonstration | Use-case diagrams, component diagrams for both apps, real code excerpts, test results with evidence, section 9 demo, comparison, conclusion (`report-corrections.md`) | Report reviewed by the group | R1–R9 |

Rules for every milestone:
- Work on a feature branch.
- No commit, push or merge without approval.
- Never use the database `crm`.
- Never run migrations or destructive SQL automatically.
- Record test results only from real runs.
