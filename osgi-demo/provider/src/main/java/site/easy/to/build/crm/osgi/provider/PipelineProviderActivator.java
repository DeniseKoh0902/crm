package site.easy.to.build.crm.osgi.provider;

import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceRegistration;
import site.easy.to.build.crm.osgi.api.PipelineSummaryService;

import java.util.Dictionary;
import java.util.Hashtable;

/** Registers the pipeline summary service when the provider bundle starts. */
public final class PipelineProviderActivator implements BundleActivator {
    private ServiceRegistration<PipelineSummaryService> registration;

    @Override
    public void start(BundleContext context) {
        Dictionary<String, Object> properties = new Hashtable<>();
        properties.put("demo.service", "pipeline-summary");
        registration = context.registerService(
                PipelineSummaryService.class,
                new PipelineSummaryServiceImpl(),
                properties);
        System.out.println("[provider] Registered PipelineSummaryService in the OSGi service registry.");
    }

    @Override
    public void stop(BundleContext context) {
        if (registration != null) {
            registration.unregister();
            registration = null;
            System.out.println("[provider] Unregistered PipelineSummaryService.");
        }
    }
}
