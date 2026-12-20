# osgi-app — OSGi implementation of the CRM

**Status: skeleton only.** The parent `pom.xml` and the planned module folders exist; no
bundle is implemented yet. Implementation starts with the proof of concept described in
[`docs/requirements/osgi-proof-of-concept.md`](../docs/requirements/osgi-proof-of-concept.md).

This is a **separate implementation** of the same application as `spring-boot-app/`. It must not
call the Spring Boot application or reuse its Spring code. Both share only the business
requirements (`docs/requirements/`) and the relational schema (`database/schema/`).

Planned architecture: Apache Felix, Declarative Services, HTTP Whiteboard,
Configuration Admin, plain JDBC (decisions G3/G4 in `docs/requirements/decision-register.md`).

| Folder | Planned bundle | PoC task | Owner |
|---|---|---|---|
| `persistence/` | DataSource + TransactionRunner | P3 | Group (shared, G15) |
| `security/` | Login, roles, CSRF | P6 | Group (shared, G15) |
| `web/` | HTTP Whiteboard base, templates | P5 | Group (shared, G15) |
| `pipeline/` | Sales Pipeline | P7 | M2 - Shaif Ahmad Bin Tufail Ahmad |
| `launcher/` | Felix runtime + config | P2 | Group (shared, G15) |
| `integration-tests/` | Felix integration tests | P9 | Group harness; each module adds its tests |

Bundles for M1, M3, M4 and M5 are added by their owners (`docs/requirements/dual-application-architecture.md`).

Databases: `crm_osgi_dev` (development) and `crm_osgi_test` (tests). The database `crm` is never used.
