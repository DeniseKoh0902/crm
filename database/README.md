# Shared database design

Both implementations (`spring-boot-app/` and `osgi-app/`) use the **same relational schema**
but **separate databases**.

| Database | Used by | How it is selected |
|---|---|---|
| `crm_springboot_dev` | Spring Boot app, local development | Default `spring.datasource.url` (override with `CRM_DB_URL`) |
| `crm_springboot_test` | Spring Boot opt-in integration tests (`*IT`, `mvn verify -Pintegration`) | `src/test/resources/application-integration-test.properties` |
| `crm_osgi_dev` | OSGi app, local development | `crm.datasource.cfg` (planned) |
| `crm_osgi_test` | OSGi integration tests | test configuration (planned) |

## The original database `crm` is protected

The database named **`crm`** (the original shared development database) is **never** used by
automated tests or by the startup of either new application:

- `schema.sql` no longer contains `USE crm;` (or any `USE` / `CREATE DATABASE`); the target
  database is chosen only by the JDBC connection.
- Spring Boot: `CrmDatabaseSafetyGuard` refuses to start if `spring.datasource.url` names `crm`.
  It runs before any DataSource or schema initialisation exists.
- OSGi (planned): the DataSource component refuses the name `crm` and stays inactive.

## Folders

| Folder | Contents |
|---|---|
| `schema/schema.sql` | Canonical schema. Must stay **identical** to `spring-boot-app/src/main/resources/schema.sql` (enforced by `DatabaseConfigurationSafetyTest`). |
| `migrations/` | Numbered, additive migrations 001–004 for databases created **before** the Sales Pipeline columns existed. Not needed for databases created from `schema/schema.sql`. Never run automatically. |
| `diagnostics/` | Read-only queries (e.g. legacy contract-linked leads). |
| `reconciliation/` | Procedure for any approved data correction. No scripts are run automatically. |
| `seed/` | Shared fictional demo/test data (to be created in OSGi PoC task P4). |

## Creating a development or test database (manual, once)

Nothing in this repository creates or migrates a database automatically. A developer does it
deliberately, for example with the MySQL client:

```sql
CREATE DATABASE crm_springboot_dev CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
```

```powershell
# Load the schema into the database you just created (never into `crm`):
Get-Content database\schema\schema.sql | mysql -u $env:SQL_NAME -p crm_springboot_dev
```

Alternatively, start the Spring Boot app once with `CRM_SQL_INIT_MODE=always` against an empty
`crm_springboot_dev`; `schema.sql` only uses `CREATE TABLE IF NOT EXISTS` and inserts the three roles.
Default startup uses `CRM_SQL_INIT_MODE=never`, so no schema script runs unless you ask for it.

Credentials always come from the environment variables `SQL_NAME` and `SQL_PASSWORD`.
