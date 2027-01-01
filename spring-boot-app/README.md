# CRM System: Spring Boot application
 
The Spring Boot version of the CRM for WIF3006 Component-Based Software Engineering. It extends an existing open-source CRM (see [Original CRM](#original-crm)) with the group's five modules. The code follows the layered structure from the Spring Boot lecture (controller → service → repository → database) and the group's Spring component diagram (`docs/crm-spring-component-diagrams.drawio`).
 
The OSGi version of the same application is in the `osgi-app` folder next to this one.
 
## Modules and status
 
| Module | Owner | New or modified features | Status |
| --- | --- | --- | --- |
| 1 Customer and User Management | Denise Koh Wei Sin | Segments, duplicate detection, merge, CSV import/export, audit log | Built and tested: segments (UC-1), duplicate detection (UC-2), merge (UC-3), CSV import and export (UC-4), audit log (UC-5) |
| 2 Sales Pipeline | Shaif Ahmad Bin Tufail Ahmad | Pipeline stages and history, lead scoring, convert to contract, win/loss, forecast | In progress: pipeline fields (PR 1), pipeline board and stage history (UC-6, UC-6.1) built and tested |
| 3 Customer Support | Shahir Izzat Danial Bin Mohd Aziz Shah | Status transitions and history, SLA, auto-escalation, survey, knowledge base | In progress: status changes (UC-11), status history (UC-11.1), SLA deadlines (UC-12), auto-escalation (UC-13), satisfaction survey (UC-14) and knowledge base search (UC-15) built and unit-tested |
| 4 Contract Management | Xie Jia | Approval, versions, renewal and expiry alerts, value report | In progress: submit for approval (UC-16), approve or reject (UC-17) and contract versions (UC-18) built and tested |
| 5 Marketing Campaign | Tan Yi Tong | Campaigns from templates, segment targeting, scheduling, open and click tracking | In progress: create campaign (UC-21) and target audience (UC-22) built and tested |
 
Update this table when your module changes.
 
## Setup
 
### What you need
 
| Tool | Notes |
| --- | --- |
| JDK 17 or later | Tested with JDK 21 (`C:\Program Files\Java\jdk-21.0.13.1`). |
| VS Code with the Extension Pack for Java | Any Java IDE works (the lecture uses Spring Tool Suite). |
| Maven | Nothing to install: the Maven Wrapper in this folder (`mvnw.cmd`) downloads it. |
| MySQL 8 Server and MySQL Workbench | Note your root password. |
 
Google login, Gmail, Drive and Calendar are optional: the app starts and normal login works without Google credentials.
 
### Run
 
From the main project folder:
 
```powershell
cd spring-boot-app
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21.0.13.1"
$env:SQL_NAME = "root"
$env:SQL_PASSWORD = '<your MySQL password>'
.\mvnw.cmd spring-boot:run
```
 
Wait for `Started CrmApplication`, then open http://localhost:8080. Keep the terminal open: closing it, or pressing Ctrl + C, stops the app.
 
The `$env:` lines last only for that terminal window. Run them again in a new terminal.
 
### First login
 
1. Open http://localhost:8080/register and create an account. **The first account becomes the manager**; later accounts become employees with status inactive until the manager activates them.
2. Log in at http://localhost:8080/login with the **username**, not the email.
3. Customers log in separately at http://localhost:8080/customer-login after a staff member creates them.
 
## Configuration
 
`src/main/resources/application.properties`:
 
| Setting | Value | Meaning |
| --- | --- | --- |
| `spring.datasource.url` | `jdbc:mysql://localhost:3306/crm?createDatabaseIfNotExist=true` | Database `crm`, created on the first run |
| `spring.datasource.username` / `password` | `@sql.name@` / `@sql.password@` | Replaced by Maven with `SQL_NAME` / `SQL_PASSWORD` when it builds |
| `spring.jpa.hibernate.ddl-auto` | `none` | Hibernate never changes tables itself |
| `spring.sql.init.mode` | `always` | Runs `schema.sql` at every startup |
| `app.base-url` | `http://localhost:8080/` | Used in emails and links |
 
The username and password are filled in **at build time**, so set `SQL_NAME` and `SQL_PASSWORD` before running `mvnw.cmd`. Never write a password into `application.properties`.
 
**Security note:** `application.properties` already contains Google OAuth credentials and a weather API key inherited from the original project, and they are on GitHub. Do not add more secrets to this file; use environment variables instead.
 
### Database tables
 
`src/main/resources/schema.sql` creates every table with `CREATE TABLE IF NOT EXISTS` and inserts the three roles (`ROLE_MANAGER`, `ROLE_EMPLOYEE`, `ROLE_CUSTOMER`). Because it runs at every startup, **a new table only needs to be added to `schema.sql`**: it is created the next time the app starts, and existing data is kept.
 
To change an existing table (e.g. add a column), `CREATE TABLE IF NOT EXISTS` does nothing on a database that already has the table. Run an `ALTER TABLE` in MySQL Workbench as well, and tell the group so everyone does the same.
 
## Project structure
 
The project uses Maven's standard layout and the lecture's "based on type" packaging, under `site.easy.to.build.crm`:
 
```
spring-boot-app/
├── pom.xml                        Spring Boot 3.1.0 parent, starters, Java 17
├── src/main/java/site/easy/to/build/crm/
│   ├── CrmApplication.java        Entry point (@SpringBootApplication)
│   ├── controller/                Presentation layer: @Controller classes, one per area
│   ├── service/<area>/            Service layer: interface + Impl per area (customer, lead, ticket, audit, ...)
│   ├── repository/                Data access layer: Spring Data JPA interfaces
│   ├── entity/                    Model: @Entity classes mapped to tables
│   ├── config/                    Security (SecurityConfig, login), event listeners
│   ├── google/                    Integration layer: Gmail, Drive, Calendar
│   ├── customValidations/         Custom validation annotations
│   ├── cron/                      Scheduled jobs
│   └── util/                      Helpers
├── src/main/resources/
│   ├── application.properties     Configuration
│   ├── schema.sql                 Tables, run at startup
│   ├── templates/                 Thymeleaf pages, one folder per area
│   │   └── general/               Shared header, left sidebar, footer
│   └── static/                    CSS, JavaScript, images
└── src/test/java/...              Tests, in the same packages as the classes they test
```
 
### Request flow
 
```
Browser → Controller → Service (interface) → Repository → MySQL
             │                                   │
             └── returns a Thymeleaf template     └── Entity mapped with @Entity / @Table
```
 
Example, Module 1 audit log: `AuditLogController` → `AuditLogService` / `AuditLogServiceImpl` → `AuditLogRepository` → table `audit_log`, entity `AuditLog`, page `templates/audit/audit-log.html`.
 
## Conventions
 
| Item | Rule | Example |
| --- | --- | --- |
| Controller | `controller/<Name>Controller.java`, annotated `@Controller` | `AuditLogController` |
| Service | Interface and `Impl` in `service/<area>/`; the `Impl` is annotated `@Service` | `service/audit/AuditLogService`, `AuditLogServiceImpl` |
| Repository | `repository/<Entity>Repository.java`, extends `JpaRepository<Entity, Id>`; no DAO classes | `AuditLogRepository` |
| Entity | `entity/<Name>.java` with `@Entity`, `@Table`, `@Column` | `AuditLog` → `audit_log` |
| Dependency injection | Constructor injection of **interfaces**; never `new` a service | `public AuditLogController(AuditLogService auditLogService)` |
| Using another module | Call its service interface, never its repository | Module 5 calls Module 1's `CustomerSegmentService` |
| Templates | `templates/<area>/<page>.html`, reusing `general/head.html`, `header.html`, `left-sidebar.html`, `footer.html` | `templates/audit/audit-log.html` |
| Menu link | Add it to `templates/general/left-sidebar.html` | Users → Audit log |
| Names | Use the names from the Spring component diagram | `DuplicateCustomerService` |
 
### URLs and access
 
`config/SecurityConfig.java` decides who can open a page from its URL:
 
| URL pattern | Who can open it |
| --- | --- |
| `/manager/**` (anywhere in the path) | Managers only |
| `/employee/**` | Managers and employees |
| `/customer/**` | Customers only |
| `/register/**`, `/css/**`, `/js/**`, `/images/**`, ... | Everyone |
| Anything else | Any logged-in user |
 
Put a manager-only page under `/manager/...` (e.g. `/manager/audit-log`) and staff pages under `/employee/...`; no change to `SecurityConfig` is needed.
 
## Adding a feature
 
Example: the customer segment pages of Module 1 (UC-1).
 
1. **Table:** add `CREATE TABLE IF NOT EXISTS customer_segment (...)` to `schema.sql`.
2. **Entity:** `entity/Segment.java` with `@Entity`, `@Table(name = "customer_segment")` and `@Column` on each field.
3. **Repository:** `repository/SegmentRepository.java` extending `JpaRepository<Segment, Integer>`. Add query methods by name if needed, e.g. `Segment findByNameIgnoreCase(String name)`.
4. **Service:** `service/segment/CustomerSegmentService.java` (interface) and `CustomerSegmentServiceImpl.java` (`@Service`), receiving the repository and any other services through the constructor. Put the business rules here, not in the controller.
5. **Controller:** add `@GetMapping` / `@PostMapping` methods that call the service and return a template name to the controller named in the component diagram (here `CustomerController`).
6. **Page:** `templates/segment/segments.html`, copied from an existing page so the header and sidebar stay the same. Add a menu link in `left-sidebar.html`.
7. **Audit log:** record important actions with `auditLogService.record(authentication, "CREATE_SEGMENT", "Segment #" + id, details)`. The action names are listed in `AuditLogService.ACTIONS`.
8. **Test:** add a unit test in `src/test/java/.../service/segment/`.
9. **Run** with `.\mvnw.cmd spring-boot:run` and try the page.
 
## Recording actions in the audit log (all modules)
 
Any module can record user activity by injecting `AuditLogService`:
 
```java
public LeadController(LeadService leadService, AuditLogService auditLogService) { ... }
 
auditLogService.record(authentication, "CHANGE_LEAD_STAGE", "Lead #" + leadId, "NEW to QUALIFIED");
```
 
Logins, failed logins and logouts are recorded automatically by `config/AuditEventListener`. Managers see all entries at Users → Audit log (http://localhost:8080/manager/audit-log).
 
## Sending emails (all modules)

Any module can send an email by injecting `EmailService`. Save the change first, then send. A failed email must never cancel the saved change, so catch `EmailException` and do not throw it again:

```java
public TicketController(TicketService ticketService, EmailService emailService) { ... }

ticketService.save(ticket);
try {
    emailService.sendText(customer.getEmail(), "Ticket update", "Your ticket was updated.");
} catch (EmailException e) {
    log.warn("Ticket saved, but the email failed: {}", e.getMessage());
}
```

Use `sendHtml` for an HTML email. `e.getMessage()` is a short reason (at most 255 characters) that can be saved or logged.

To see test emails, start Mailpit and open http://localhost:8025:

```powershell
docker run -d --name crm-mail -p 1025:1025 -p 8025:8025 axllent/mailpit
```

The app still starts and works without Mailpit; only the emails fail.

Overdue tickets are checked every 15 minutes. To check every minute for testing, set `$env:SLA_CHECK_CRON = "0 * * * * *"` before starting the app.

## Tests
 
Unit tests use JUnit 5, Mockito and AssertJ (from `spring-boot-starter-test`) and need no database:
 
```powershell
.\mvnw.cmd test -Dtest=AuditLogServiceImplTest
```
 
`CrmApplicationTests` starts the whole application, so it needs MySQL running and `SQL_NAME` / `SQL_PASSWORD` set. `.\mvnw.cmd test` without them fails on that test only.
 
## Troubleshooting
 
| Problem | Fix |
| --- | --- |
| `Access denied for user 'root'@'localhost'` | Wrong MySQL password. Set `$env:SQL_PASSWORD` again and rerun (the value is applied when Maven builds). |
| `Communications link failure` | MySQL is not running. Start the `MySQL80` service. |
| `Port 8080 was already in use` | The app is already running in another terminal. Stop it there first. |
| Browser shows `ERR_CONNECTION_REFUSED` | The app has not started yet or has stopped. Wait for `Started CrmApplication`, or read the error above it in the terminal. |
| `NoSuchFieldError ... JCImport` during compile | Lombok is too old for your JDK. `pom.xml` sets `lombok.version` 1.18.36; check it is still there. |
| A new table is missing | Check the `CREATE TABLE IF NOT EXISTS` in `schema.sql` for SQL errors in the startup log. |
| A page shows "access denied" | The URL is under `/manager/` and you are logged in as an employee, or under `/customer/` as staff. |
| Login fails although the password is right | Log in with the username, not the email. New employees stay inactive until the manager activates them. |
 
## Original CRM
 
This application starts from the open-source CRM by wp-ahmed ([github.com/wp-ahmed/crm](https://github.com/wp-ahmed/crm)), reached through the forks NA-Anthony/crm and DeniseKoh0902/crm. The original README states the MIT licence. Its existing features are:
 
- Login with a username and password, or with Google; roles Manager, Employee and Customer
- User management by the manager: create users, assign roles, activate accounts
- Customers, leads, tickets and contracts: create, view, update, delete, assign to employees
- Customer portal: customers see their own leads, tickets and contracts
- Email templates built with a drag-and-drop editor (Unlayer), and automatic emails when records change
- Google Gmail, Drive and Calendar integration (needs Google credentials)
- Dashboard, user profiles and notification settings
 
## Known limitations
 
- A segment that a campaign uses cannot be deleted only once the Module 5 campaign table has a foreign key to `customer_segment.id`.
- The Google features need valid Google OAuth credentials and are outside the assessed modules.
 