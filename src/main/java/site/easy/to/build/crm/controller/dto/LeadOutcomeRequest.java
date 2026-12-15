package site.easy.to.build.crm.controller.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import site.easy.to.build.crm.entity.PipelineStage;

public class LeadOutcomeRequest {
    @NotNull(message = "Outcome is required")
    private PipelineStage outcome;

    @Size(max = 200, message = "Lost reason must be 200 characters or fewer")
    private String lostReason;

    public PipelineStage getOutcome() {
        return outcome;
    }

    public void setOutcome(PipelineStage outcome) {
        this.outcome = outcome;
    }

    public String getLostReason() {
        return lostReason;
    }

    public void setLostReason(String lostReason) {
        this.lostReason = lostReason;
    }
}
