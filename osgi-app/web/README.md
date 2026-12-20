# web (planned bundle: crm-osgi-web)

Not implemented yet - placeholder for OSGi PoC task P5.
**Shared infrastructure, owned by the group (owner and interfaces: decision G15 in `docs/requirements/decision-register.md`).** Not part of any single module.

- Exports `...web.api`: `TemplateRenderer`.
- Thymeleaf (not an OSGi bundle - embedded in this bundle); fallback: plain server-side HTML.
- Registers static CSS/JS as HTTP Whiteboard resources (copied from the Spring app).
