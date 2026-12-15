package site.easy.to.build.crm.osgi.launcher;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BundleManifestTest {
    private static final Path BUNDLES = Path.of("target", "bundles");

    @Test
    void apiExportsTheSharedServiceContract() throws IOException {
        Manifest manifest = manifest("pipeline-api.jar");
        assertEquals("site.easy.to.build.crm.osgi.pipeline.api", manifest.getMainAttributes().getValue("Bundle-SymbolicName"));
        assertTrue(manifest.getMainAttributes().getValue("Export-Package").contains("site.easy.to.build.crm.osgi.api"));
    }

    @Test
    void providerAndConsumerHaveActivatorsAndImportTheApi() throws IOException {
        Manifest provider = manifest("pipeline-provider.jar");
        Manifest consumer = manifest("pipeline-consumer.jar");

        assertNotNull(provider.getMainAttributes().getValue("Bundle-Activator"));
        assertNotNull(consumer.getMainAttributes().getValue("Bundle-Activator"));
        assertTrue(provider.getMainAttributes().getValue("Import-Package").contains("site.easy.to.build.crm.osgi.api"));
        assertTrue(consumer.getMainAttributes().getValue("Import-Package").contains("site.easy.to.build.crm.osgi.api"));
        assertNull(provider.getMainAttributes().getValue("Export-Package"));
        assertNull(consumer.getMainAttributes().getValue("Export-Package"));
        assertFalse(containsApiClasses("pipeline-provider.jar"));
        assertFalse(containsApiClasses("pipeline-consumer.jar"));
    }

    private Manifest manifest(String name) throws IOException {
        try (JarFile jar = new JarFile(BUNDLES.resolve(name).toFile())) {
            return jar.getManifest();
        }
    }

    private boolean containsApiClasses(String name) throws IOException {
        try (JarFile jar = new JarFile(BUNDLES.resolve(name).toFile())) {
            return jar.stream().anyMatch(entry ->
                    entry.getName().startsWith("site/easy/to/build/crm/osgi/api/"));
        }
    }
}
