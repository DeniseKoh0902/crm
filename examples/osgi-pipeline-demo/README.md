# Standalone Apache Felix OSGi Demonstration

> Moved from `osgi-demo/` in Phase 4.3 and kept as a working reference. The full OSGi CRM is developed separately in `osgi-app/`.

This is a small educational OSGi application that runs separately from the Spring Boot CRM. It uses Apache Felix as a real OSGi framework; the CRM itself is not converted to OSGi and does not call these demo services.

## What OSGi is

OSGi is a Java modular system. A framework installs bundles, resolves their package imports against package exports, controls bundle lifecycle, and provides a service registry for runtime communication between bundles.

## Bundles in this example

- **API** (`pipeline-api`) declares `PipelineSummaryService` and the immutable `PipelineLeadSnapshot` DTO, and exports `site.easy.to.build.crm.osgi.api`.
- **Provider** (`pipeline-provider`) imports that API package, implements the service, and registers it from `PipelineProviderActivator.start`. Its activator explicitly unregisters the service in `stop`.
- **Consumer** (`pipeline-consumer`) imports the same API package, looks up the service in the OSGi registry, invokes it with fictional in-memory lead snapshots, and releases its service reference in `stop`.
- **Launcher** starts an Apache Felix Framework instance, installs and resolves all three bundles, starts them in dependency order, reports states, then stops them in reverse order and shuts down Felix.

The API is installed as its own bundle. The provider and consumer have generated OSGi manifests that import that package; they do not package copies of API classes. The demo data is not read from the CRM database.

## Build and run (Windows PowerShell)

Run these commands from the repository root. Maven must be on `PATH`, and `java -version` should report Java 17 or newer.

```powershell
mvn -f examples/osgi-pipeline-demo/pom.xml clean verify

$launcher = "examples\osgi-pipeline-demo\launcher"
$classpath = (Get-Content "$launcher\target\classpath.txt" -Raw).Trim()
Push-Location $launcher
try {
    java --add-opens=java.base/java.net=ALL-UNNAMED `
        -cp "target/classes;$classpath" `
        site.easy.to.build.crm.osgi.launcher.FelixDemoLauncher
}
finally {
    Pop-Location
}
```

Felix creates its framework cache in a newly created temporary directory for each run. The launcher stops the bundles/framework and removes that temporary cache, including when startup fails partway through. Bundle JARs are copied to `examples/osgi-pipeline-demo/launcher/target/bundles` during the Maven test-resource phase.

## Expected output

Bundle IDs and Felix's own informational messages can vary. The demonstration messages should include output similar to:

```text
[launcher] Starting Apache Felix framework.
[launcher] Installed site.easy.to.build.crm.osgi.pipeline.api from pipeline-api.jar.
[launcher] Installed site.easy.to.build.crm.osgi.pipeline.provider from pipeline-provider.jar.
[launcher] Installed site.easy.to.build.crm.osgi.pipeline.consumer from pipeline-consumer.jar.
[launcher] site.easy.to.build.crm.osgi.pipeline.provider state=RESOLVED
[launcher] site.easy.to.build.crm.osgi.pipeline.consumer state=RESOLVED
[provider] Registered PipelineSummaryService in the OSGi service registry.
[consumer] Discovered PipelineSummaryService from the OSGi registry.
[consumer] Result: Pipeline summary: 3 leads (NEW=2, QUALIFIED=1)
[consumer] Released PipelineSummaryService reference.
[provider] Unregistered PipelineSummaryService.
[launcher] Stopping Apache Felix framework.
[launcher] Framework shutdown complete.
```

## Presentation walkthrough

1. Point out the three JARs in `launcher/target/bundles` and their manifests (`Bundle-SymbolicName`, the API export/import headers, and provider/consumer `Bundle-Activator` headers).
2. Run the PowerShell command and explain `INSTALLED` → `RESOLVED` → `ACTIVE` as Felix checks imports and starts the bundles.
3. Show that the provider registers `PipelineSummaryService` through `BundleContext` and the consumer finds it through the OSGi service registry. The consumer receives the API type through the shared API bundle, not by calling the provider implementation directly.
4. Show reverse-order stop, reference release, provider unregister, and framework shutdown.
5. State clearly that Spring Boot and OSGi coexist as separate processes in this coursework demonstration. The existing CRM is still a Spring Boot WAR and has no Spring-to-OSGi bridge or OSGi runtime dependency.

## Tests

`mvn -f examples/osgi-pipeline-demo/pom.xml clean verify` checks generated manifests and starts a fresh Felix framework with a JUnit temporary storage directory. The integration test verifies bundle resolution and activation, service discovery and invocation, provider service removal, and framework shutdown. It does not start the CRM or access MySQL.

## Limits

This proves a genuine OSGi bundle lifecycle and OSGi service registry in a small companion application. It does not demonstrate Spring beans becoming OSGi services, nor does it make CRM business logic dynamically loadable. That would require a separate integration design and is outside this demonstration's scope.
