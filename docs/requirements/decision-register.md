# Decision register

Status as of the Phase 4.3 repository migration. Update this file through Pull Requests.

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
| E8 | The Phase 4.2 architecture and roadmap are the working direction. |
| E9 | Lead scoring and outcome rules are unchanged. |

## Decisions requiring group approval

| # | Decision | Recommendation | Impact if changed |
|---|---|---|---|
| G1 | The four other modules: names, students, use cases | Group to supply | Blocks UML, shared APIs, task allocation |
| G2 | Separate development databases (formal approval of E5) | Approve | Shared DB → demo data collisions |
| G3 | Plain JDBC for OSGi persistence | Approve | JPA in OSGi → extra risk spike |
| G4 | Declarative Services + HTTP Whiteboard; Thymeleaf embedded, plain HTML fallback | Approve, subject to PoC | UI layer rework only |
| G5 | Six pipeline stages NEW, QUALIFIED, PROPOSAL, NEGOTIATION, WON, LOST | Keep | DB values, both apps, tests |
| G6 | Repository owner, name, visibility, default branch (`master`), reviewers, merge commits (no squash) | `master`, merge commits | Workflow only |
| G7 | CL-8: may a *legacy* contract-linked lead be marked WON through the UI? | No — locked until reconciliation | Rule CL-8, tests T9c |
| G8 | Both apps share user accounts and BCrypt hashes | Approve | Separate demo logins otherwise |
| G9 | Inherited security flaws are fixed in both versions | Approve | Bugs copied into OSGi otherwise |
| G10 | Named data owner for any reconciliation | Group to name | Reconciliation cannot proceed |

## Questions for the lecturer

| # | Question | Options |
|---|---|---|
| L1 | Must Gmail, Drive and Calendar be reproduced in OSGi? | A full parity · B reduced optional OSGi bundles · C exclusion with explicit approval and documentation |
| L2 | Is the weather widget required in both versions? | Yes / No |
| L3 | Is equivalence of use cases, business rules and data — with a simpler OSGi user interface — acceptable? | Yes / No |

## Missing information

- Modules 2–5 (G1), repository owner/reviewers (G6), data owner (G10).
- Submission and presentation dates.
- Any member code that already exists elsewhere.
- Licence: the original README says "MIT", but no LICENSE file exists upstream (see `NOTICE`).
