# Requirements (shared by both implementations)

| File | Contents |
|---|---|
| `module-allocation.md` | The five modules and their owners (modules 2–5 still to be provided) |
| `decision-register.md` | Established decisions, group approvals, lecturer questions, missing information |
| `sales-pipeline-parity.md` | Sales Pipeline use cases, rules (incl. contract-linked rules CL-1…CL-8) and shared test IDs |
| `osgi-proof-of-concept.md` | First OSGi vertical slice: tasks and acceptance criteria |

Each module adds its own `<module>.md` from the template in `module-allocation.md`.
Both `spring-boot-app/` and `osgi-app/` reference the same use-case and test IDs.
