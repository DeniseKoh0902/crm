package site.easy.to.build.crm.osgi.consumer;

import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;
import site.easy.to.build.crm.osgi.api.PipelineLeadSnapshot;
import site.easy.to.build.crm.osgi.api.PipelineSummaryService;

import java.util.List;

/** Discovers and uses the provider service while this bundle is active. */
public final class PipelineConsumerActivator implements BundleActivator {
    private ServiceReference<PipelineSummaryService> serviceReference;

    @Override
    public void start(BundleContext context) {
        serviceReference = context.getServiceReference(PipelineSummaryService.class);
        if (serviceReference == null) {
            throw new IllegalStateException("PipelineSummaryService is not registered.");
        }

        PipelineSummaryService service = context.getService(serviceReference);
        if (service == null) {
            context.ungetService(serviceReference);
            serviceReference = null;
            throw new IllegalStateException("PipelineSummaryService could not be acquired.");
        }

        System.out.println("[consumer] Discovered PipelineSummaryService from the OSGi registry.");
        List<PipelineLeadSnapshot> sample = List.of(
                new PipelineLeadSnapshot("Demo lead A", "NEW"),
                new PipelineLeadSnapshot("Demo lead B", "QUALIFIED"),
                new PipelineLeadSnapshot("Demo lead C", "NEW"));
        System.out.println("[consumer] Result: " + service.summarize(sample));
    }

    @Override
    public void stop(BundleContext context) {
        if (serviceReference != null) {
            context.ungetService(serviceReference);
            serviceReference = null;
            System.out.println("[consumer] Released PipelineSummaryService reference.");
        }
    }
}
