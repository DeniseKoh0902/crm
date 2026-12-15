package site.easy.to.build.crm.osgi.provider;

import site.easy.to.build.crm.osgi.api.PipelineLeadSnapshot;
import site.easy.to.build.crm.osgi.api.PipelineSummaryService;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** OSGi service implementation supplied by the provider bundle. */
public final class PipelineSummaryServiceImpl implements PipelineSummaryService {
    @Override
    public String summarize(List<PipelineLeadSnapshot> leads) {
        if (leads == null || leads.isEmpty()) {
            return "Pipeline summary: no leads";
        }

        Map<String, Long> countByStage = leads.stream()
                .collect(Collectors.groupingBy(
                        PipelineLeadSnapshot::stage,
                        TreeMap::new,
                        Collectors.counting()));
        String counts = countByStage.entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining(", "));
        return "Pipeline summary: " + leads.size() + " leads (" + counts + ")";
    }
}
