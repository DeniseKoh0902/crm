# CRM — WIF3006 Component-Based Software Engineering

One CRM application, implemented twice with two component models:

| Folder | Implementation | Status |
|---|---|---|
| [`spring-boot-app/`](spring-boot-app/) | Spring Boot 3.1 (Spring MVC, Spring Security, Spring Data JPA, Thymeleaf, MySQL) | Original CRM + Sales Pipeline (Phases 1–3) |
| [`osgi-app/`](osgi-app/) | OSGi (Apache Felix, Declarative Services, HTTP Whiteboard, JDBC) | Skeleton only — proof of concept not started |

Course: WIF3006 Component-Based Software Engineering, Universiti Malaya, Semester 1 2026/2027.

## Repository layout

```
README.md, NOTICE          this file; origin, attribution and licensing status
database/                  shared schema, migrations, read-only diagnostics, seed, reconciliation
spring-boot-app/           Spring Boot implementation (Maven project, original README inside)
osgi-app/                  OSGi implementation (Maven multi-module parent)
examples/osgi-pipeline-demo/  earlier standalone Felix example (kept as a working reference)
docs/requirements/         modules, decision register, parity specifications, PoC plan
docs/uml/ docs/report/ docs/presentation/
test-evidence/             actual test reports and manual test records
```

## Origin

- **Inherited from the original CRM** ([wp-ahmed/crm](https://github.com/wp-ahmed/crm), reached
  through the fork chain `NA-Anthony/crm` → `DeniseKoh0902/crm`): the whole Spring Boot application
  except the items below — authentication (form, customer and Google OAuth login), employee and
  customer management, leads, tickets, contracts, email templates and notification settings,
  Google Gmail/Drive/Calendar integration, customer portal, dashboard. Its Git history is
  preserved; the original README is kept at [`spring-boot-app/README.md`](spring-boot-app/README.md).
- **Developed by our group:**
  - The **Sales Pipeline module** (pipeline board, stage transitions and history, lead priority
    scoring, WON/LOST outcomes, contract conversion), migrations `001`–`004`, and the standalone
    OSGi example — commits `1b768c2` and `4f5de94`.
  - The repository restructuring and database-safety changes (Phase 4.3).
  - The **OSGi application** in `osgi-app/`, which is a **separate implementation** of the same
    application and does not reuse the Spring code.
  - The four other group modules (to be added; see `docs/requirements/module-allocation.md`).
- **Licence:** the original README states MIT, but no LICENSE file exists upstream. No licence file
  has been added; see [`NOTICE`](NOTICE).

## Databases — read before running anything

| Database | Used by |
|---|---|
| `crm_springboot_dev` | Spring Boot app (default) |
| `crm_springboot_test` | Spring Boot opt-in integration tests |
| `crm_osgi_dev` / `crm_osgi_test` | OSGi app / OSGi tests (planned) |

The original database **`crm` is never used** by automated tests or by application startup; the
Spring Boot app refuses to start if pointed at it. Nothing creates or migrates a database
automatically. Setup steps: [`database/README.md`](database/README.md).

Credentials come only from the environment variables `SQL_NAME` and `SQL_PASSWORD` (read at runtime).

## Build and test

```powershell
# Spring Boot: unit and web-slice tests (no database needed)
mvn -f spring-boot-app/pom.xml test

# Spring Boot: opt-in integration tests against crm_springboot_test (create that DB first)
mvn -f spring-boot-app/pom.xml verify -Pintegration

# Original standalone OSGi example
mvn -f examples/osgi-pipeline-demo/pom.xml verify

# OSGi application skeleton (no modules yet)
mvn -f osgi-app/pom.xml validate
```

Run the Spring Boot app (after creating `crm_springboot_dev`, see `database/README.md`):

```powershell
mvn -f spring-boot-app/pom.xml spring-boot:run
```

## Git workflow

- Default branch: `master` (changes only through Pull Requests with at least one review and passing builds).
- Branch names: `feature/<module>-spring-<topic>`, `feature/<module>-osgi-<topic>`, `fix/<id>`, `docs/<topic>`, `chore/<topic>`.
- Use merge commits (not squash) so each member's commits remain visible.
- Never commit credentials or local `.cfg` files containing them.
