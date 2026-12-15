package site.easy.to.build.crm.osgi.launcher;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.Constants;
import org.osgi.framework.FrameworkEvent;
import org.osgi.framework.ServiceReference;
import org.osgi.framework.launch.Framework;
import org.osgi.framework.launch.FrameworkFactory;
import org.osgi.framework.wiring.FrameworkWiring;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FelixLifecycleIntegrationTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void bundlesResolveExchangeServiceAndShutDownCleanly() throws Exception {
        FrameworkFactory factory = ServiceLoader.load(FrameworkFactory.class)
                .findFirst().orElseThrow();
        Map<String, String> configuration = new HashMap<>();
        configuration.put(Constants.FRAMEWORK_STORAGE, temporaryDirectory.resolve("felix-cache").toString());
        configuration.put(Constants.FRAMEWORK_STORAGE_CLEAN, Constants.FRAMEWORK_STORAGE_CLEAN_ONFIRSTINIT);
        Framework framework = factory.newFramework(configuration);
        FrameworkEvent shutdownEvent = null;
        Bundle api = null;
        Bundle provider = null;
        Bundle consumer = null;
        try {
            framework.init();
            framework.start();
            BundleContext context = framework.getBundleContext();
            api = context.installBundle(bundleUrl("pipeline-api.jar"));
            provider = context.installBundle(bundleUrl("pipeline-provider.jar"));
            consumer = context.installBundle(bundleUrl("pipeline-consumer.jar"));
            List<Bundle> bundles = List.of(api, provider, consumer);

            FrameworkWiring wiring = framework.adapt(FrameworkWiring.class);
            assertTrue(wiring.resolveBundles(bundles));
            api.start();
            provider.start();
            assertEquals(Bundle.ACTIVE, provider.getState());

            BundleContext apiContext = api.getBundleContext();
            ServiceReference<?> serviceReference = apiContext.getServiceReference(
                    "site.easy.to.build.crm.osgi.api.PipelineSummaryService");
            assertNotNull(serviceReference);
            assertNotNull(apiContext.getService(serviceReference));

            PrintStream originalOut = System.out;
            ByteArrayOutputStream consumerOutput = new ByteArrayOutputStream();
            try (PrintStream capture = new PrintStream(consumerOutput, true, StandardCharsets.UTF_8)) {
                System.setOut(capture);
                consumer.start();
            } finally {
                System.setOut(originalOut);
            }
            assertEquals(Bundle.ACTIVE, consumer.getState());
            String output = consumerOutput.toString(StandardCharsets.UTF_8);
            assertTrue(output.contains("Discovered PipelineSummaryService"));
            assertTrue(output.contains("Pipeline summary: 3 leads (NEW=2, QUALIFIED=1)"));

            consumer.stop();
            apiContext.ungetService(serviceReference);
            provider.stop();
            assertEquals(Bundle.RESOLVED, provider.getState());
            assertNull(apiContext.getServiceReference("site.easy.to.build.crm.osgi.api.PipelineSummaryService"));
            assertEquals(Bundle.ACTIVE, framework.getState());
        } finally {
            if (framework.getState() == Bundle.ACTIVE) {
                if (consumer != null && consumer.getState() == Bundle.ACTIVE) consumer.stop();
                if (provider != null && provider.getState() == Bundle.ACTIVE) provider.stop();
                if (api != null && api.getState() == Bundle.ACTIVE) api.stop();
                framework.stop();
                shutdownEvent = framework.waitForStop(10_000L);
            }
        }
        assertNotNull(shutdownEvent);
        assertEquals(FrameworkEvent.STOPPED, shutdownEvent.getType());
    }

    private String bundleUrl(String filename) throws Exception {
        Path jar = Path.of("target", "bundles", filename).toAbsolutePath().normalize();
        assertTrue(Files.isRegularFile(jar), "Expected built bundle at " + jar);
        return jar.toUri().toString();
    }
}
