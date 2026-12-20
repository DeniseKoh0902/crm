package site.easy.to.build.crm.service.lead.scoring;

import site.easy.to.build.crm.entity.Lead;

import java.time.LocalDateTime;

public interface LeadScoringService {
    int calculateScore(Lead lead, LocalDateTime mostRecentActionAt, LocalDateTime now);

    void recalculate(Lead lead);

    void recalculateLead(int leadId);

    int recalculateForCustomer(int customerId);

    int refreshAllScores();
}
