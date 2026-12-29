package site.easy.to.build.crm.service.lead;

import site.easy.to.build.crm.entity.LeadAction;

import java.util.List;

public interface LeadActionService {
    public void save(LeadAction leadAction);

    /** The history of a lead, ordered by time and then by ID (UC-6.1). */
    List<LeadAction> history(int leadId);
}
