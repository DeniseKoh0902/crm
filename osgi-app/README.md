# CRM System: OSGi application

The OSGi implementation of the CRM for WIF3006 Component-Based Software Engineering. Each module is a set of bundles that run in Apache Felix and find each other through the OSGi service registry. The bundles follow the group's OSGi component diagram (`docs/crm-osgi-component-diagrams.drawio`) and the structure taught in the OSGi lecture: interface bundles, implementation bundles and client bundles, wired by Declarative Services through component XML files.

The Spring Boot version of the same application is in the `spring-boot-app` folder next to this one.

## Bundles and status

| Bundle | Role (component diagram) | Owner | Status |
| --- | --- | --- | --- |
| `crm-api` | Interface bundle: every module's service interfaces and shared model classes | All | Started: Module 1 package `crm.api.customer` |
| `crm-customer` | Module 1 Customer and User Management | Denise Koh Wei Sin | In progress: `AuditLogService` (UC-5) works, in memory |
| `crm-sales` | Module 2 Sales Pipeline | Shaif Ahmad Bin Tufail Ahmad | Not started |
| `crm-support` | Module 3 Customer Support | Shahir Izzat Danial Bin Mohd Aziz Shah | Not started |
| `crm-contract` | Module 4 Contract Management | Xie Jia | Not started |
| `crm-marketing` | Module 5 Marketing Campaign | Tan Yi Tong | Not started |
| `crm-web` | Client bundle: servlets and pages for all modules | All | Started: Module 1 audit log page at `/audit` |
| `crm-persistence` | Shared `DataSource` (MySQL connection) | To be agreed | Not started |
| `crm-notification` | Shared `EmailService` | To be agreed | Not started |

Update this table when your bundle changes.

## Setup

### What you need

| Tool | Notes |
| --- | --- |
| JDK 17 or later | Tested with JDK 21 (`C:\Program Files\Java\jdk-21.0.13.1`). |
| VS Code with the Extension Pack for Java | Eclipse also works, but these instructions use the terminal. |
| Maven | Nothing to install: the Maven Wrapper in this folder (`mvnw.cmd`) downloads it. |
| Apache Felix | Nothing to install: already in `felix/`. |

### First run

From the main project folder:

```powershell
cd osgi-app
.\run.ps1
```

If Windows blocks the script, run `powershell -ExecutionPolicy Bypass -File .\run.ps1` instead.

`run.ps1` does three things:

1. Builds every bundle with Maven (`.\mvnw.cmd -f pom.xml package`).
2. Copies each `crm-*` bundle JAR into `felix/bundle/`.
3. Starts Felix with a clean cache (`java -jar bin\felix.jar` in `felix/`).

`run.ps1` sets `JAVA_HOME` to `C:\Program Files\Java\jdk-21.0.13.1` if it isn't already set. On another computer, set your own first, e.g. `$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"`.

You should see the Gogo console start, followed by:

```
g! [INFO] Started Jetty 9.4.58... at port(s) HTTP:8081 on context path /
[crm-web] AuditLogService BOUND
[crm-web] Audit log page available at /audit
```

Then open **http://localhost:8081/audit** in your browser. Keep the terminal open: closing it stops the app.

Jetty writes its startup messages to the error stream, so some terminals show them in red. That is normal.

### Web pages

| Page | URL | Module |
| --- | --- | --- |
| Audit log (UC-5) | http://localhost:8081/audit | Module 1 |

The OSGi app uses port **8081**, set in `felix/conf/config.properties`, so it can run next to the Spring Boot app on 8080.

### Gogo console commands

| Command | What it does |
| --- | --- |
| `lb` | Lists bundles with their IDs and states |
| `scr:list` | Lists Declarative Services components and their states (`ACTIVE`, `UNSATISFIED REFERENCE`) |
| `stop <id>` / `start <id>` | Stops or starts one bundle while the framework keeps running |
| `stop 0` | Shuts down Felix |

### Demo: dynamic service binding

1. Open http://localhost:8081/audit and record a test entry with the form.
2. In the terminal, run `lb` and note the ID of crm-customer (usually 2).
3. Run `stop 2`. The terminal prints `UNBOUND`. Refresh the page: it says "Audit log service unavailable".
4. Run `start 2`. The terminal prints `BOUND`. Refresh the page: it works again, without restarting the framework. The earlier entries are gone, because the data is kept in memory.

Spring starts and stops the whole application context together; OSGi can remove and add a service while the application keeps running.

## Runtime: Apache Felix

| Bundle in `felix/` | Version | Purpose |
| --- | --- | --- |
| Apache Felix framework (`bin/felix.jar`) | 7.0.5 | The OSGi framework: module, life cycle and service layers, and the service registry |
| Apache Felix Declarative Services (SCR) | 2.2.10 | Reads component XML files, registers services and injects references |
| OSGi Component, Promise and Function APIs | 1.5.1, 1.3.0, 1.2.0 | Required by Declarative Services |
| Apache Felix Gogo runtime, shell and command | 1.1.6, 1.1.4, 1.1.2 | The `g!` console |
| Apache Felix HTTP Jetty | 4.2.32 | Web server (Jetty 9.4) with the HTTP Whiteboard: serves every Servlet service registered by a bundle |
| Apache Felix Servlet API | 1.2.0 | The `javax.servlet` packages used by the servlets |

`felix/conf/config.properties` contains:

```
felix.auto.deploy.action=install,start
org.osgi.service.http.port=8081
```

The first line installs and starts every JAR in `felix/bundle/`; the second sets the web port.

Apache Karaf is not used. Karaf is a larger runtime built on Felix or Equinox that adds features files, hot deployment and a web console; this project does not need them. Configuration Admin, shown in the component diagram, is a Felix bundle to be added when the configuration part is built.

### Re-creating the `felix/` folder

The `felix/` folder is committed, so you normally do not need this. To download it again from Maven Central:

```powershell
cd osgi-app
mkdir felix\bin, felix\conf, felix\bundle
$jars = "org.apache.felix:org.apache.felix.main:7.0.5",
        "org.apache.felix:org.apache.felix.gogo.runtime:1.1.6",
        "org.apache.felix:org.apache.felix.gogo.shell:1.1.4",
        "org.apache.felix:org.apache.felix.gogo.command:1.1.2",
        "org.apache.felix:org.apache.felix.scr:2.2.10",
        "org.osgi:org.osgi.service.component:1.5.1",
        "org.osgi:org.osgi.util.promise:1.3.0",
        "org.osgi:org.osgi.util.function:1.2.0",
        "org.apache.felix:org.apache.felix.http.jetty:4.2.32",
        "org.apache.felix:org.apache.felix.http.servlet-api:1.2.0"
foreach ($j in $jars) { .\mvnw.cmd -q org.apache.maven.plugins:maven-dependency-plugin:3.6.1:copy "-Dartifact=$j" "-DoutputDirectory=felix\bundle" }
Move-Item felix\bundle\org.apache.felix.main-7.0.5.jar felix\bin\felix.jar
"felix.auto.deploy.action=install,start", "org.osgi.service.http.port=8081" | Set-Content -Encoding ascii felix\conf\config.properties
```

## Project structure

```
osgi-app/
├── pom.xml                  Parent build: module list, versions, maven-bundle-plugin
├── crm-api/                 Interface bundle
│   └── src/main/java/crm/api/
│       └── customer/            Module 1 interfaces (each module has its own package)
├── crm-customer/            Module 1 implementation bundle
│   └── src/main/
│       ├── java/crm/customer/impl/
│       └── resources/OSGI-INF/  Component XML files
├── crm-web/                 Client bundle: servlets and pages
│   └── src/main/
│       ├── java/crm/web/
│       │   ├── Html.java            Shared page layout, menu and HTML escaping
│       │   └── AuditLogServlet.java Audit log page (/audit)
│       └── resources/OSGI-INF/
│           └── audit-servlet.xml    Servlet component: provides Servlet, references AuditLogService
├── felix/                   OSGi runtime (bin/, conf/, bundle/)
└── run.ps1                  Build, deploy and start
```

### How it maps to the lecture

| Lecture (age calculator example) | This project |
| --- | --- |
| Interface bundle `codabook.agecalculator.osgi.ifce`, exports its package | `crm-api`, exports `crm.api.*` |
| Implementation bundle `...osgi.impl`, imports the interface, publishes a service in `component.xml` | `crm-customer`, `crm-sales`, ...: import `crm.api.*`, export nothing, publish services in `OSGI-INF/*.xml` |
| Client bundle `...osgi.client` with `activate`, `gotService`, `lostService` | `crm-web`: each servlet uses the same three methods and finds its service with `context.locateService` |
| `MANIFEST.MF` written in Eclipse | `MANIFEST.MF` generated by `maven-bundle-plugin` from each `pom.xml` |
| Eclipse Equinox | Apache Felix (also named in the lecture as an OSGi framework) |

## Conventions

| Item | Rule | Example |
| --- | --- | --- |
| Bundle folder and `Bundle-Name` | Name from the component diagram | `crm-sales` |
| `Bundle-SymbolicName` | Same name with dots | `crm.sales` |
| Interfaces | In `crm-api`, in your module's package; names as in the component diagram, no "I" prefix | `crm.api.sales.LeadService` |
| Implementation classes | In your bundle's `impl` package, never exported | `crm.sales.impl.LeadServiceImpl` |
| Component XML | One file per component in `src/main/resources/OSGI-INF/`, all listed in `Service-Component` | `OSGI-INF/lead.xml` |
| Component name | `<bundle symbolic name>.<component>` | `crm.sales.lead` |
| Using another module | Only through its interface in `crm-api` and a `<reference>` in your component XML; never import another module's `impl` package | Module 5 references `crm.api.customer.CustomerSegmentService` |

Only add your own package to `crm-api`, so members do not overwrite each other's files.

## Adding your module bundle

Example for Module 2, `crm-sales`.

**1. Add your interfaces to crm-api** in `crm-api/src/main/java/crm/api/sales/`, e.g. `LeadService.java`. crm-api already exports every `crm.api.*` package, so its `pom.xml` does not change.

**2. Create `crm-sales/pom.xml`:**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>crm.osgi</groupId>
    <artifactId>crm-osgi-app</artifactId>
    <version>1.0.0</version>
  </parent>
  <artifactId>crm-sales</artifactId>
  <packaging>bundle</packaging>

  <dependencies>
    <dependency>
      <groupId>crm.osgi</groupId>
      <artifactId>crm-api</artifactId>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.apache.felix</groupId>
        <artifactId>maven-bundle-plugin</artifactId>
        <configuration>
          <instructions>
            <Bundle-SymbolicName>crm.sales</Bundle-SymbolicName>
            <Bundle-Name>crm-sales</Bundle-Name>
            <Private-Package>crm.sales.impl</Private-Package>
            <Export-Package></Export-Package>
            <Service-Component>OSGI-INF/lead.xml</Service-Component>
          </instructions>
        </configuration>
      </plugin>
    </plugins>
  </build>
</project>
```

The empty `<Export-Package></Export-Package>` keeps your implementation hidden: without it, the plugin may export your package.

**3. Write the implementation** in `crm-sales/src/main/java/crm/sales/impl/LeadServiceImpl.java`.

**4. Publish it as a service** in `crm-sales/src/main/resources/OSGI-INF/lead.xml`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<scr:component xmlns:scr="http://www.osgi.org/xmlns/scr/v1.1.0"
               name="crm.sales.lead">
   <implementation class="crm.sales.impl.LeadServiceImpl"/>
   <service>
      <provide interface="crm.api.sales.LeadService"/>
   </service>
</scr:component>
```

**5. To use another module's service** (e.g. Module 4's `ContractService`), add a reference to your component XML and bind/unbind methods to your class:

```xml
   <reference name="Contract"
              interface="crm.api.contract.ContractService"
              cardinality="1..1" policy="dynamic"
              bind="bindContract" unbind="unbindContract"/>
```

Use `cardinality="0..1"` if your component should keep working while that service is missing.

**6. Register the bundle** in the parent `osgi-app/pom.xml`:

```xml
  <modules>
    <module>crm-api</module>
    <module>crm-customer</module>
    <module>crm-sales</module>
    <module>crm-web</module>
  </modules>
```

**7. Run `.\run.ps1`.** It picks up every `crm-*` bundle automatically. Check with `lb` that your bundle is `Active` and with `scr:list` that your component is `ACTIVE`.

## Adding a web page

Pages live in `crm-web`. Copy `AuditLogServlet` as a starting point. Example for a leads page:

**1. Write the servlet** in `crm-web/src/main/java/crm/web/LeadServlet.java`. Extend `HttpServlet`, keep the `activate`, `gotService` and `lostService` methods, and look up your service in `doGet`/`doPost` with `context.locateService("Lead", reference)`. Build the page with `Html.header("Leads")` and `Html.footer()`, and pass every value from the user or the database through `Html.esc(...)` so it cannot inject HTML.

**2. Declare it** in `crm-web/src/main/resources/OSGI-INF/lead-servlet.xml`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<scr:component xmlns:scr="http://www.osgi.org/xmlns/scr/v1.1.0"
               name="crm.web.leadservlet">
   <implementation class="crm.web.LeadServlet"/>
   <property name="osgi.http.whiteboard.servlet.pattern" type="String" value="/leads"/>
   <service>
      <provide interface="javax.servlet.Servlet"/>
   </service>
   <reference name="Lead"
              interface="crm.api.sales.LeadService"
              cardinality="0..1" policy="dynamic"
              bind="gotService" unbind="lostService"/>
</scr:component>
```

`cardinality="0..1"` lets the page load, and show a "service unavailable" message, while your module bundle is stopped.

**3. Add the file** to `Service-Component` in `crm-web/pom.xml`, separated by commas: `OSGI-INF/audit-servlet.xml,OSGI-INF/lead-servlet.xml`.

**4. Add a menu link** in `Html.header(...)`.

**5. Run `.\run.ps1`** and open http://localhost:8081/leads.

## Viewing a generated manifest

For the report, to show `Export-Package`, `Import-Package` and `Service-Component`:

```powershell
.\mvnw.cmd -f pom.xml package
tar -xOf crm-customer\target\crm-customer-1.0.0.jar META-INF/MANIFEST.MF
```

## Troubleshooting

| Problem | Fix |
| --- | --- |
| Felix runs old code | `run.ps1` clears `felix/felix-cache/` on each start. If you start Felix another way, delete that folder first. |
| A bundle stays `Installed`, not `Active` | A package it imports is missing. The error message names it: usually an interface not yet in `crm-api`, or a missing `<dependency>` in your `pom.xml`. |
| `Unable to resolve org.apache.felix.scr ... org.osgi.service.component` | `felix/bundle/org.osgi.service.component-1.5.1.jar` is missing; see "Re-creating the felix/ folder". |
| `scr:list` shows `UNSATISFIED REFERENCE` | A service your component requires is not registered. Check that the providing bundle is `Active` and its component XML is listed in `Service-Component`. |
| `Command not found: scr:list` | Declarative Services has not finished starting. Wait a moment and try again. |
| `No config.properties found` | Start Felix from the `felix` folder (`java -jar bin\felix.jar`) so it finds `conf/config.properties`. |
| Build fails with `release version 17 not supported` | `JAVA_HOME` points to an older JDK. Set it to JDK 17 or later. |
| Browser cannot reach http://localhost:8081 | Felix is not running, or another program uses port 8081. Check the terminal for `Started Jetty ... HTTP:8081`, or change the port in `felix/conf/config.properties`. |
| A new page returns 404 | Its component XML is not listed in `Service-Component` in `crm-web/pom.xml`, or the `osgi.http.whiteboard.servlet.pattern` value differs from the URL. Check `scr:list`. |

## Known limitations

- Services keep data in memory until `crm-persistence` provides a MySQL `DataSource`; data is lost when a bundle stops.
- The pages have no login yet. The Spring Boot version keeps its existing login and roles.
- The Spring Boot app uses port 8080 and the OSGi app uses 8081, so both can run during the demo.
