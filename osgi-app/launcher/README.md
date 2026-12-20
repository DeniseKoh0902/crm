# launcher (planned module: crm-osgi-launcher)

Not implemented yet - placeholder for OSGi PoC task P2.
**Shared infrastructure, owned by the group (owner and interfaces: decision G15 in `docs/requirements/decision-register.md`).** Not part of any single module.

Starts Apache Felix, installs the bundle list, points Felix FileInstall at `config/`
(`crm.datasource.cfg`, `crm.pipeline.cfg`) and includes the Gogo shell for live demos.
Re-uses the lifecycle/cleanup approach of `examples/osgi-pipeline-demo/launcher`.
