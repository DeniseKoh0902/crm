# Dual-application architecture (Spring Boot and OSGi)

**Status:** the Spring Boot architecture describes the existing code. The OSGi architecture is a plan; nothing in `osgi-app/` is implemented yet.

## 1. What the lecturer requires

> "It should be the same app that needs to be developed using two different frameworks (1. Spring/Spring Boot and 2. OSGi)."

This means **two complete, independently runnable applications**:
- `spring-boot-app/`: a Spring Boot WAR (or executable WAR) containing the inherited CRM plus modules M1–M5.
- `osgi-app/`: a set of OSGi bundles running on Apache Felix, containing the same CRM functionality plus modules M1–M5.

Each application has its own database (E5): `crm_springboot_*` and `crm_osgi_*`.

**Correction to the group report, page 13 (section 6, "Integration approach").** The report says: "the Spring Boot application starts an embedded OSGi framework and obtains module services from its registry." That is **one** application using both technologies. It does not provide a second, complete OSGi implementation of the same app, so it does not satisfy the lecturer's clarification and is **not** the architecture of this project. Spring Boot does not host OSGi, and OSGi does not host Spring. See `report-corrections.md` RC2.

## 2. What is shared and what is not

| Shared (one copy, used by both) | Not shared (separate per application) |
|---|---|
| Requirements, use-case IDs (`use-case-catalogue.md`) | Source code: no Java code is copied between the apps or put in a common jar |
| Business rules (e.g. SP1–SP8, CL-1…CL-8) | Build: `spring-boot-app/pom.xml` and `osgi-app/pom.xml` are independent |
| Test-case IDs and expected results | Test code (each app writes its own tests for the shared IDs) |
| Database schema (`database/schema/schema.sql`) and migrations | Database instances (`crm_springboot_*` and `crm_osgi_*`) |
| Seed data definition (`database/seed/`) | Configuration format (Spring properties vs Configuration Admin `.cfg`) |
| User accounts and BCrypt hash format (G8, pending) | User interface templates (the OSGi interface may be simpler, L3) |

Why no shared Java code? Each module must show how *its* framework handles components, dependencies and lifecycle. If both apps imported the same service jar, the OSGi version would just be a wrapper around Spring-style code.

## 3. Spring Boot application (existing, extended)

| Layer | Technology |
|---|---|
| Runtime | Spring Boot 3.1.0, Java 17, embedded Tomcat, WAR packaging |
| Components | Spring IoC container; `@Service`, `@Repository`, `@Controller`; constructor injection |
| Web | Spring MVC and Thymeleaf |
| Security | Spring Security: two filter chains (employee and customer), form login and Google OAuth2, BCrypt |
| Persistence | Spring Data JPA / Hibernate on MySQL 8 |
| Configuration | `application.properties`, environment variables (`CRM_DB_URL`, `SQL_NAME`, `SQL_PASSWORD`), `CrmDatabaseSafetyGuard` refusing `crm` |
| Scheduling | `@Scheduled` / `SmartLifecycle` components (e.g. `LeadScoreRefreshScheduler`) |
| Integrations | Google Gmail, Drive and Calendar APIs through the user's OAuth token (L1 pending) |

**Module packaging:** package by module under `site.easy.to.build.crm`. A module consists of its entity, repository, service interface plus implementation, controller and templates. New group code is added in each module's packages; inherited code stays where it is.

**Inter-module calls:** a module depends only on another module's **service interface**, injected by Spring. It never uses another module's repository directly.

| Caller | Callee interface | Purpose |
|---|---|---|
| M2 Sales Pipeline | M4 `ContractService` | Convert a WON lead into a contract (IT2) |
| M5 Marketing Campaign | M1 customer segment service | Select campaign recipients (IT1) |
| M1 merge | M2, M3, M4 lead/ticket/contract services | Re-point records to the surviving customer (IT3) |
| M3, M4, M5 | Email service | Notifications and scheduled sends (G13) |

## 4. OSGi application (planned)

| Layer | Technology |
|---|---|
| Runtime | Apache Felix framework 8.1.0 (OSGi Core R8), Java 17, Gogo shell |
| Components | Declarative Services (Felix SCR): `@Component`, `@Reference`, `@Activate` / `@Deactivate` |
| Wiring | OSGi service registry; each bundle exports only its `api` package |
| Web | HTTP Whiteboard (Felix HTTP Jetty): servlets and filters registered as services; Thymeleaf embedded in the `web` bundle (plain HTML fallback, G4) |
| Security | `security` bundle: user store, embedded BCrypt compatible with `$2a$` hashes, session login, `AuthFilter` (role + CSRF) |
| Persistence | Plain JDBC (G3) through a `DataSource` service from the `persistence` bundle (`MysqlDataSource`); `TransactionRunner`; refuses `crm` |
| Configuration | Configuration Admin + FileInstall (`launcher/config/*.cfg`); a component waits until its required configuration exists |
| Scheduling | DS components owning a `ScheduledExecutorService`, started in `@Activate` and stopped in `@Deactivate` |
| Build | Maven + maven-bundle-plugin 6.2.0 |

**Planned bundles:**

| Bundle | Contents | Owner |
|---|---|---|
| `launcher` | Felix start-up, bundle list, `config/` | Shared (infrastructure, G15) |
| `persistence` | DataSource, transactions, database-name guard | Shared (G15) |
| `security` | Users, roles, login, `AuthFilter`, `CurrentUser` | Shared (G15); user/role functions belong to M1 |
| `web` | Template rendering, layout, static resources | Shared (G15) |
| `customer` | M1 Customer and User Management | Denise Koh Wei Sin |
| `pipeline` | M2 Sales Pipeline (leads, board, scoring, forecast) | Shaif Ahmad Bin Tufail Ahmad |
| `support` | M3 Customer Support (tickets, SLA, survey, knowledge base) | Shahir Izzat Danial Bin Mohd Aziz Shah |
| `contract` | M4 Contract Management | Xie Jia |
| `campaign` | M5 Marketing Campaign | Tan Yi Tong |
| `google-*` | Gmail, Drive, Calendar | **PENDING LECTURER CONFIRMATION (L1)** |
| `integration-tests` | Tests against `crm_osgi_test` | Shared harness (G15); module tests by each owner |

Only `persistence`, `security`, `web`, `pipeline`, `launcher` and `integration-tests` have placeholder folders today. The module bundles are created when their owners start work. The names are proposals; the owner of a bundle may rename it.

**Inter-module calls (OSGi):** the same dependencies as section 3, expressed as DS references to services published by the other bundle's `api` package. For example, `pipeline` declares `@Reference ContractService`; `campaign` declares `@Reference CustomerSegmentService`. Whether each reference is mandatory or optional is decided per dependency. Example: the pipeline board still works when `contract` is stopped, but the convert button is hidden. This dynamic behaviour is what the OSGi version demonstrates and Spring does not.

## 5. Side-by-side concept mapping (for the report's comparison section)

| Concept | Spring Boot | OSGi |
|---|---|---|
| Component | Spring bean | DS component |
| Dependency injection | Constructor injection by the IoC container | `@Reference` resolved through the service registry |
| Module boundary | Java packages (convention only) | Bundle with `Export-Package`; non-exported packages are invisible |
| Lifecycle | Application context start/stop (whole app) | Each bundle/component can start, stop or update while the framework runs |
| Configuration | Properties and environment variables | Configuration Admin, changeable at runtime |
| Web endpoint | `@Controller` mapping | Whiteboard servlet service |
| Persistence | JPA repositories | JDBC DAOs |
| Scheduling | `@Scheduled` | DS component with an executor |

## 6. Rules both applications follow

- Neither application starts against a database named `crm` (Spring guard exists; OSGi guard planned, AC12).
- No credentials are stored in the repository; they are supplied at runtime.
- No automatic schema scripts or migrations run at startup.
- Contract-linked lead rules CL-1…CL-7 behave the same in both applications; CL-8 waits for G7.
- Inherited security flaws are fixed in both applications (G9) rather than copied.
