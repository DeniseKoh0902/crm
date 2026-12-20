# Shared seed data (placeholder)

Not created yet — OSGi proof-of-concept task P4. Shared data, owned by the group (decision G15); each module owner supplies the rows their module needs.

Planned: one fictional SQL script usable for `crm_springboot_dev`, `crm_osgi_dev` and the two
`_test` databases, containing users for each role (manager, two employees, one customer), about
12 leads across all pipeline stages, one converted WON lead with a contract, and one **legacy**
NEW lead linked to a contract (to test rules CL-1, CL-2, CL-4 and CL-7).
Passwords will be BCrypt (`$2a$`) hashes of documented demo-only passwords. No real personal data.
