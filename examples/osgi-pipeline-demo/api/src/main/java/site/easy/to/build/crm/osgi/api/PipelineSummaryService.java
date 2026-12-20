package site.easy.to.build.crm.osgi.api;

import java.util.List;

/** Service contract shared between independent OSGi bundles. */
public interface PipelineSummaryService {
    String summarize(List<PipelineLeadSnapshot> leads);
}
