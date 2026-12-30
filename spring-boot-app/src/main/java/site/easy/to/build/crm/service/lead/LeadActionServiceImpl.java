package site.easy.to.build.crm.service.lead;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.repository.LeadActionRepository;
import site.easy.to.build.crm.entity.LeadAction;

import java.util.List;

@Service
public class LeadActionServiceImpl implements LeadActionService{

    private final LeadActionRepository leadActionRepository;
    private final LeadScoringService leadScoringService;

    public LeadActionServiceImpl(LeadActionRepository leadActionRepository, LeadScoringService leadScoringService) {
        this.leadActionRepository = leadActionRepository;
        this.leadScoringService = leadScoringService;
    }

    @Override
    @Transactional
    public void save(LeadAction leadAction) {
        leadActionRepository.save(leadAction);
        leadScoringService.calculateScore(leadAction.getLead().getLeadId());
    }

    @Override
    public List<LeadAction> history(int leadId) {
        return leadActionRepository.findByLeadLeadIdOrderByTimestampAscIdAsc(leadId);
    }
}
