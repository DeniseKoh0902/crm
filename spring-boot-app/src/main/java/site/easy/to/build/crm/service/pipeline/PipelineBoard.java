package site.easy.to.build.crm.service.pipeline;

import org.springframework.data.domain.Page;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.PipelineStage;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One page of the pipeline board.
 *
 * @param contractLinkedLeadIds ids of the leads on this page that have a contract (rule CL-7)
 */
public record PipelineBoard(Page<Lead> page, Map<PipelineStage, List<Lead>> leadsByStage,
                            Set<Integer> contractLinkedLeadIds) {

    public PipelineBoard(Page<Lead> page, Map<PipelineStage, List<Lead>> leadsByStage) {
        this(page, leadsByStage, Set.of());
    }
}
