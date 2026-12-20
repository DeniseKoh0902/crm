# Decision register

Status as of Phase 4.4 (module requirements), 2026-12-21. Update this file through Pull Requests.

## Established decisions

| # | Decision |
|---|---|
| E1 | The same complete CRM is implemented with Spring Boot and with OSGi; every member's module is in both. |
| E2 | The Spring Boot version starts from a copy of the existing CRM, with the group's modules added. |
| E3 | The original repository (`DeniseKoh0902/crm`), its `master` default branch and `feature/sales-pipeline` remain untouched. |
| E4 | This repository's default branch is `master` unless the group explicitly decides otherwise (G6). |
| E5 | Databases: `crm_springboot_dev`, `crm_springboot_test`, `crm_osgi_dev`, `crm_osgi_test`. The database `crm` is never used by automated tests or application startup; `USE crm` is removed from the copied schema. |
| E6 | Gmail, Drive and Calendar remain in the OSGi scope until the lecturer decides (L1). The weather widget is unresolved (L2). |
| E7 | Contract-linked lead rules CL-1 … CL-7 (`sales-pipeline-parity.md`). Legacy records are identified read-only and never updated automatically. |
| E8 | The architecture in `dual-application-architecture.md` (two independent applications; no OSGi embedded in Spring Boot) and `implementation-roadmap.md` are the working direction. |
| E9 | Lead scoring and outcome rules are unchanged. |
| E10 | The five modules and their use cases are taken from the group report ("CBSE AA (2).pdf", pages 5–10): M1 Customer and User Management, M2 Sales Pipeline, M3 Customer Support, M4 Contract Management, M5 Marketing Campaign (`module-allocation.md`, `use-case-catalogue.md`). Student assignment: see G14. |

## Decisions requiring group approval

| # | Decision | Recommendation | Impact if changed |
|---|---|---|---|
| G1 | The four other modules: names, students, use cases | **Resolved by the group report** (E10); formal confirmation of the distribution is G14 | — |
| G2 | Separate development databases (formal approval of E5) | Approve | Shared DB → demo data collisions |
| G3 | Plain JDBC for OSGi persistence | Approve | JPA in OSGi → extra risk spike |
| G4 | Declarative Services + HTTP Whiteboard; Thymeleaf embedded, plain HTML fallback | Approve, subject to PoC | UI layer rework only |
| G5 | Six pipeline stages NEW, QUALIFIED, PROPOSAL, NEGOTIATION, WON, LOST | Keep | DB values, both apps, tests |
| G6 | Repository owner, name, visibility, default branch (`master`), reviewers, merge commits (no squash) | `master`, merge commits | Workflow only |
| G7 | CL-8: may a *legacy* contract-linked lead be marked WON through the UI? | No — locked until reconciliation | Rule CL-8, tests T9c |
| G8 | Both apps share user accounts and BCrypt hashes | Approve | Separate demo logins otherwise |
| G9 | Inherited security flaws are fixed in both versions | Approve | Bugs copied into OSGi otherwise |
| G10 | Named data owner for any reconciliation | Group to name | Reconciliation cannot proceed |
| G11 | Owner of inherited functions not assigned to any module (Gmail, Drive, Calendar, Google consent, notification settings, customer portal, dashboard/weather, account setup: X-UC01…X-UC08) | Group to assign (shared, or one member each) | These are not ported to OSGi if nobody owns them |
| G12 | Sales forecast (M2-UC06) data source: no estimated-value or close-date field exists | Option A: new nullable `estimated_value` and `expected_close_date` on `trigger_lead` (migration 005); forecast = Σ value × score / 100 over open stages | Option B (contract amount) is not a forecast; option C changes the report's requirement |
| G13 | Email delivery for scheduled jobs (M3 SLA/escalation, M4 alerts, M5 campaigns): the existing CRM sends only through the logged-in user's Gmail OAuth token, which a background job does not have | Group to choose (e.g. a stored service-account/SMTP sender, or in-app notifications), also depends on L1 | Scheduled sends cannot work as written |
| G14 | Confirm the task distribution (report p5 says "proposed, to be confirmed") and name the group leader ("[fill in]") | Group to confirm | Ownership in all documents is provisional |
| G15 | Owner of the shared OSGi infrastructure (launcher, persistence, security, web, seed data, integration-test harness) and the interfaces modules depend on (`DataSource`/`TransactionRunner`, `AuthService`/`CurrentUser`/`AuthFilter`, `TemplateRenderer`) | Group leader assigns an owner; interfaces agreed before module bundles depend on them | Members build competing infrastructure; module bundles cannot run end to end |

## Questions for the lecturer

| # | Question | Options |
|---|---|---|
| L1 | Must Gmail, Drive and Calendar be reproduced in OSGi? | A full parity · B reduced optional OSGi bundles · C exclusion with explicit approval and documentation |
| L2 | Is the weather widget required in both versions? | Yes / No |
| L3 | Is equivalence of use cases, business rules and data — with a simpler OSGi user interface — acceptable? | Yes / No |

## Missing information

- Confirmed task distribution and group leader (G14), repository owner/reviewers (G6), data owner (G10), owner of unassigned inherited functions (G11), owner of the shared OSGi infrastructure (G15).
- Forecast data source (G12) and scheduled email channel (G13).
- Lecturer answers L1–L3. The report's statement that Google integration is "optional, and is not assessed" is not a lecturer confirmation.
- Submission and presentation dates.
- Any member code that already exists elsewhere.
- Licence: the original README says "MIT", but no LICENSE file exists upstream (see `NOTICE`).

## Known inherited defects (Phase 4.1 audit, Spring Boot code)

Other documents refer to these IDs. They are fixed in both applications once G9 is approved (roadmap R3, R8), **by the owner of the affected module**. The owner column is a proposal based on `module-allocation.md` and is subject to G14.

| ID | Defect | Proposed owner |
|---|---|---|
| S1 (N1) | Customer portal detail views do not check that the record belongs to the logged-in customer | M3/M4 for their portal pages; customer portal shell per G11 |
| S2 | Lead update does not check ownership | M2 — **fixed in Spring Boot, Phase 4.5** |
| S3 | Contract update allows an employee to take over another employee's contract | M4 |
| S4 (N2) | Customer profile form accepts a tampered `customerId` | M1 |
| S5 | The `customer-contracts` listing is not restricted | M4 |
| D1 | Editing a lead erases `lost_reason` | M2 — **fixed in Spring Boot, Phase 4.5** |
| D2 | A contract's customer can differ from its lead's customer (diagnostic Q2) | M2 + M4 (conversion path) |
| D3 | Legacy contract-linked leads not in stage WON (diagnostic Q1; CL-4…CL-6) | M2 (data owner per G10) |
| D4 | Deleting a lead that has a contract fails with a database error | M2 — **Spring Boot now refuses the delete with a message (Phase 4.5)** |
| D5 (N4) | The customer-change score refresh hook is probably ineffective with a real JPA merge | M2, agreed with M1 (`CustomerServiceImpl`) |
| D6 | Possible NullPointerException in `LeadController` (lines ~256 and ~478) | M2 — **fixed in Spring Boot, Phase 4.5** |
| D7 (N3) | `meetingId` may be cleared when a lead is edited | M2 — **confirmed and fixed in Spring Boot, Phase 4.5** |
| D8 | Lead edit with a validation error throws a NullPointerException for employees (form-bound lead has no manager) | M2 — **found and fixed in Phase 4.5** |
