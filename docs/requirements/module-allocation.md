# Module allocation (WIF3006 Group 4)

**Source:** group report *CBSE AA (2).pdf*, sections 1, 2 and 5.1 (pages 5–10).

The group is **extending the existing CRM**: the inherited CRM functionality is the foundation,
and each member adds new and modified functionality to one module on top of it. The lecturer
requires the **same complete application** in both component models, so **every module —
existing, modified and new functionality — is implemented in both `spring-boot-app/` and
`osgi-app/`**.

> **Status of this allocation:** the report states that the task distribution is
> *"Proposed distribution, to be confirmed by the group"*, and the group leader field is
> *"[fill in]"*. The module-to-student assignment below is taken from the report; the
> distribution is **not yet formally confirmed** (decision G14).

| Module | Student | Matric |
|---|---|---|
| M1 Customer and User Management | Denise Koh Wei Sin | 23004977 |
| M2 Sales Pipeline | Shaif Ahmad Bin Tufail Ahmad | 24067901 |
| M3 Customer Support | Shahir Izzat Danial Bin Mohd Aziz Shah | 23004934 |
| M4 Contract Management | Xie Jia | 23054220 |
| M5 Marketing Campaign | Tan Yi Tong | 23004954 |

Proposed per-member responsibilities (report section 2): module diagrams, module development in
**Spring and OSGi**, module test cases, and the module's report and presentation sections.
All members share architecture and database design, integration testing and UAT, and the shared
report sections and comparison.

Use-case details: [`use-case-catalogue.md`](use-case-catalogue.md). Status: [`application-parity-matrix.md`](application-parity-matrix.md).

---

## M1 — Customer and User Management (Denise Koh Wei Sin, 23004977)

| Kind | Functionality | Use cases |
|---|---|---|
| Existing | Credential login; Google login; user and role management; page access control; customer management; own profile management | M1-UC07 … M1-UC12 |
| Modified | None stated in the report | — |
| New | Customer segmentation; duplicate customer detection; merge duplicate customers; import customers from CSV; export customers to CSV; view user activity audit log | M1-UC01 … M1-UC06 |

Note from the report: Google Gmail, Drive and Calendar are described as "existing and optional,
and not part of the assessed modules". This is **pending lecturer confirmation (L1)** because of
the lecturer's later instruction that the same complete application must be built in both frameworks.

## M2 — Sales Pipeline (Shaif Ahmad Bin Tufail Ahmad, 24067901)

Owner's personal scope, dependencies and plan: `my-sales-pipeline-scope.md`. Detailed rules: `sales-pipeline-parity.md`.

| Kind | Functionality | Use cases |
|---|---|---|
| Existing | Lead CRUD; lead status; lead assignment; lead action history | M2-UC07 … M2-UC09 |
| Modified | Lead status extended into a pipeline board with stage movement; lead action log extended to record stage changes (stage history) | M2-UC02, M2-UC03 (M2-UC09 extended) |
| New | Lead priority score; WON/LOST with lost reason; convert WON lead into a pre-filled contract; sales forecast report | M2-UC01, M2-UC04, M2-UC05, M2-UC06 |

Spring Boot Phases 1–3 (score, board, move, outcomes, conversion) are implemented and were
verified in the new repository by automated tests (117 tests passing, Phase 4.3). The **sales
forecast report is NOT IMPLEMENTED**, and its data source is undefined (decision G12).

## M3 — Customer Support (Shahir Izzat Danial Bin Mohd Aziz Shah, 23004934)

| Kind | Functionality | Use cases |
|---|---|---|
| Existing | Ticket CRUD; ticket priority; ticket status; ticket assignment; email notifications | M3-UC06 … M3-UC08 |
| Modified | Status updates enforce allowed transitions and record status history | M3-UC01 |
| New | SLA deadlines; automatic escalation of overdue tickets (sets the existing `escalated` status); customer satisfaction survey; knowledge base search | M3-UC02 … M3-UC05 |

## M4 — Contract Management (Xie Jia, 23054220)

| Kind | Functionality | Use cases |
|---|---|---|
| Existing | Contract CRUD; attachments; customer contract viewing; contract expiration checker (partially implemented in the inherited code) | M4-UC06 … M4-UC08 |
| Modified | Existing expiration checker fixed and extended into renewal and expiry alerts | M4-UC04 |
| New | Submit for approval; approve or reject with reason; contract version history; contract value report | M4-UC01 … M4-UC03, M4-UC05 |

## M5 — Marketing Campaign (Tan Yi Tong, 23004954)

| Kind | Functionality | Use cases |
|---|---|---|
| Existing | Email template builder (drag-and-drop) | M5-UC06 |
| Modified | None stated in the report | — |
| New | Create campaign from template and customer segment; schedule campaign; send scheduled campaign; record opens and clicks; view open and click results | M5-UC01 … M5-UC05 |

---

## Inherited functionality without a module owner

Gmail, Drive, Calendar, Google consent settings, email notification settings, customer portal
views, the dashboard and weather widget, and account setup (registration and passwords) are
inherited, but no module in the report owns them. They are listed as X-UC01 … X-UC08 in the
catalogue. Ownership is **decision G11**; the scope of the Google features and the weather widget
is **pending lecturer confirmation (L1, L2)**.

## Cross-module dependencies (from the report's integration tests, section 8.6)

| From | To | Dependency |
|---|---|---|
| M5 Create/send campaign | M1 Segment customers | Campaign recipients come from a segment (IT1) |
| M2 Convert won lead | M4 Contract Management | The converted contract appears in M4 (IT2) |
| M1 Merge customers | M2, M3, M4 (and M5 events) | Linked records follow the kept customer (IT3) |
| M3, M4, M5 scheduled emails | Email delivery | Decision G13 |

## Template for a module specification (`<module>.md`)

- Module, student, use-case IDs (from the catalogue)
- Business rules and validation
- Spring Boot design (packages, controllers, services, repositories)
- OSGi design (bundle, exported API package, DS components, servlets)
- Database changes (new tables/columns; numbered migration)
- Dependencies on other modules
- Shared test cases (IDs used by both implementations)
- UML files in `docs/uml/`
- Live demonstration steps
