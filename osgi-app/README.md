# osgi-app — OSGi implementation of the CRM

**Status: skeleton only.** The parent `pom.xml` and the planned module folders exist; no
bundle is implemented yet. Implementation starts with the proof of concept described in
[`docs/requirements/osgi-proof-of-concept.md`](../docs/requirements/osgi-proof-of-concept.md).

This is a **separate implementation** of the same application as `spring-boot-app/`. It must not
call the Spring Boot application or reuse its Spring code. Both share only the business
requirements (`docs/requirements/`) and the relational schema (`database/schema/`).

Planned architecture: Apache Felix, Declarative Services, HTTP Whiteboard,
Configuration Admin, plain JDBC (decisions G3/G4 in `docs/requirements/decision-register.md`).

| Folder | Planned bundle | PoC task |
|---|---|---|
| `persistence/` | DataSource + TransactionRunner | P3 |
| `security/` | Login, roles, CSRF | P6 |
| `web/` | HTTP Whiteboard base, templates | P5 |
| `pipeline/` | Sales Pipeline | P7 |
| `launcher/` | Felix runtime + config | P2 |
| `integration-tests/` | Felix integration tests | P9 |

Databases: `crm_osgi_dev` (development) and `crm_osgi_test` (tests). The database `crm` is never used.
