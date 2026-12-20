package site.easy.to.build.crm.osgi.launcher;

import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.BundleException;
import org.osgi.framework.Constants;
import org.osgi.framework.FrameworkEvent;
import org.osgi.framework.launch.Framework;
import org.osgi.framework.launch.FrameworkFactory;
import org.osgi.framework.wiring.FrameworkWiring;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;

/** Starts a short-lived Felix framework and demonstrates bundle/service lifecycle. */
public final class FelixDemoLauncher {
    private FelixDemoLauncher() { }

    public static void main(String[] args) throws Exception {
        Path bundleDirectory = args.length > 0
                ? Path.of(args[0]).toAbsolutePath().normalize()
                : Path.of("target", "bundles").toAbsolutePath().normalize();
        run(bundleDirectory);
    }

    static void run(Path bundleDirectory) throws Exception {
        Path cache = Files.createTempDirectory("crm-osgi-felix-");
        Framework framework = null;
        List<Bundle> installed = new ArrayList<>();
        try {
            FrameworkFactory factory = ServiceLoader.load(FrameworkFactory.class)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("No OSGi FrameworkFactory is available."));
            Map<String, String> configuration = new HashMap<>();
            configuration.put(Constants.FRAMEWORK_STORAGE, cache.toString());
            configuration.put(Constants.FRAMEWORK_STORAGE_CLEAN, Constants.FRAMEWORK_STORAGE_CLEAN_ONFIRSTINIT);
            framework = factory.newFramework(configuration);

            System.out.println("[launcher] Starting Apache Felix framework.");
            framework.init();
            framework.start();
            BundleContext context = framework.getBundleContext();

            Bundle api = install(context, bundleDirectory.resolve("pipeline-api.jar"), installed);
            Bundle provider = install(context, bundleDirectory.resolve("pipeline-provider.jar"), installed);
            Bundle consumer = install(context, bundleDirectory.resolve("pipeline-consumer.jar"), installed);

            FrameworkWiring wiring = framework.adapt(FrameworkWiring.class);
            if (!wiring.resolveBundles(installed)) {
                throw new BundleException("Felix could not resolve all demonstration bundles.");
            }
            printState(api);
            printState(provider);
            printState(consumer);

            api.start();
            printState(api);
            provider.start();
            printState(provider);
            consumer.start();
            printState(consumer);
        } finally {
            if (framework != null) {
                stopBundlesInReverse(installed);
                try {
                    if (framework.getState() != Bundle.UNINSTALLED) {
                        System.out.println("[launcher] Stopping Apache Felix framework.");
                        framework.stop();
                        FrameworkEvent shutdown = framework.waitForStop(10_000L);
                        if (shutdown.getType() == FrameworkEvent.WAIT_TIMEDOUT) {
                            throw new IllegalStateException("Timed out while stopping the Felix framework.");
                        }
                    }
                    System.out.println("[launcher] Framework shutdown complete.");
                } catch (InterruptedException shutdownFailure) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Could not shut down the Felix framework cleanly.", shutdownFailure);
                } catch (BundleException shutdownFailure) {
                    throw new IllegalStateException("Could not shut down the Felix framework cleanly.", shutdownFailure);
                }
            }
            deleteTemporaryTree(cache);
        }
    }

    private static Bundle install(BundleContext context, Path jar, List<Bundle> installed)
            throws IOException, BundleException {
        if (!Files.isRegularFile(jar)) {
            throw new IOException("Required OSGi bundle JAR was not found: " + jar);
        }
        Bundle bundle;
        try (var input = Files.newInputStream(jar)) {
            bundle = context.installBundle(jar.toUri().toString(), input);
        }
        installed.add(bundle);
        System.out.println("[launcher] Installed " + bundle.getSymbolicName() + " from " + jar.getFileName() + ".");
        return bundle;
    }

    private static void printState(Bundle bundle) {
        System.out.println("[launcher] " + bundle.getSymbolicName() + " state=" + stateName(bundle.getState()));
    }

    private static String stateName(int state) {
        return switch (state) {
            case Bundle.UNINSTALLED -> "UNINSTALLED";
            case Bundle.INSTALLED -> "INSTALLED";
            case Bundle.RESOLVED -> "RESOLVED";
            case Bundle.STARTING -> "STARTING";
            case Bundle.STOPPING -> "STOPPING";
            case Bundle.ACTIVE -> "ACTIVE";
            default -> "UNKNOWN(" + state + ")";
        };
    }

    private static void stopBundlesInReverse(List<Bundle> installed) {
        for (int index = installed.size() - 1; index >= 0; index--) {
            Bundle bundle = installed.get(index);
            if (bundle.getState() == Bundle.ACTIVE) {
                try {
                    System.out.println("[launcher] Stopping " + bundle.getSymbolicName() + ".");
                    bundle.stop();
                    printState(bundle);
                } catch (BundleException stopFailure) {
                    System.err.println("[launcher] Failed to stop " + bundle.getSymbolicName() + ": " + stopFailure.getMessage());
                }
            }
        }
    }

    private static void deleteTemporaryTree(Path root) throws IOException {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }
}
