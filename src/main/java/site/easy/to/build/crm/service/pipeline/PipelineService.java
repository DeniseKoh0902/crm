package site.easy.to.build.crm.service.pipeline;

import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.LeadAction;
import site.easy.to.build.crm.entity.PipelineStage;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface PipelineService {
    PipelineBoard getPipelineBoard(int userId, boolean manager, Pageable pageable);

    PipelineStage getPipelineStage(int leadId, int userId, boolean manager);

    void moveLead(int leadId, String destinationStage, int userId, boolean manager);

    void updateOutcome(int leadId, PipelineStage outcome, String lostReason, int userId, boolean manager);

    List<LeadAction> getStageHistory(int leadId, int userId, boolean manager);
}
