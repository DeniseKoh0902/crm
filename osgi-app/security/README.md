# security (planned bundle: crm-osgi-security)

Not implemented yet - placeholder for OSGi PoC task P6.

- Exports `...security.api`: `AuthService`, `CurrentUser(id, username, roles)`.
- Internal: JDBC user store (users, user_roles, roles), BCrypt check compatible with the
  Spring app's `$2a$` hashes, login/logout servlets, HTTP Whiteboard `AuthFilter`
  (session, role, CSRF on POST).
