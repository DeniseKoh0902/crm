# Requirements (shared by both implementations)

| File | Contents |
|---|---|
| `my-sales-pipeline-scope.md` | Personal scope of the M2 owner (Shaif): Sales Pipeline only, both apps, dependencies on shared infrastructure and M1/M4 |
| `module-allocation.md` | The five modules (M1–M5), owners, existing/modified/new functions, cross-module dependencies |
| `use-case-catalogue.md` | Every use case with its ID (M1-UC01 … M5-UC06, X-UC01 … X-UC08) |
| `application-parity-matrix.md` | Implementation and test status of each use case in Spring Boot and OSGi |
| `dual-application-architecture.md` | The two independent applications: stacks, bundles, shared vs not shared |
| `sales-pipeline-parity.md` | M2 Sales Pipeline rules SP1–SP8, contract-linked rules CL-1…CL-8, forecast data gap, shared test IDs |
| `osgi-proof-of-concept.md` | First OSGi vertical slice: tasks and acceptance criteria |
| `implementation-roadmap.md` | Milestones R0–R10 |
| `report-corrections.md` | Corrections needed in the group report (RC1–RC13) |
| `decision-register.md` | Established decisions, group approvals, lecturer questions, missing information |

Each module adds its own `<module>.md` from the template in `module-allocation.md`.
Both `spring-boot-app/` and `osgi-app/` reference the same use-case and test IDs.
