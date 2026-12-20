# persistence (planned bundle: crm-osgi-persistence)

Not implemented yet - placeholder for OSGi PoC task P3.
**Shared infrastructure, owned by the group (owner and interfaces: decision G15 in `docs/requirements/decision-register.md`).** Not part of any single module.

- DS component `DataSourceComponent`: requires Configuration Admin PID `crm.datasource`
  (url, plus the *names* of the environment variables holding user and password, e.g. SQL_NAME / SQL_PASSWORD).
- Builds a `com.mysql.cj.jdbc.MysqlDataSource` directly (no DriverManager) and registers `javax.sql.DataSource`.
- Refuses the protected database name `crm` (component stays inactive and logs an error).
- Exports `...persistence.api` with `TransactionRunner` only.
- Default dev target: `crm_osgi_dev`; tests: `crm_osgi_test`.
