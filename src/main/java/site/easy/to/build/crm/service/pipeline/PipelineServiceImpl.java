package site.easy.to.build.crm.service.pipeline;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.LeadAction;
import site.easy.to.build.crm.entity.PipelineStage;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.repository.LeadActionRepository;
import site.easy.to.build.crm.service.lead.LeadActionService;
import site.easy.to.build.crm.service.lead.LeadService;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class PipelineServiceImpl implements PipelineService {
    private static final int ACTION_COLUMN_LIMIT = 255;
    private static final String STAGE_CHANGE_PREFIX = "Pipeline stage changed from ";

    private final LeadService leadService;
    private final LeadActionService leadActionService;
    private final LeadActionRepository leadActionRepository;

    public PipelineServiceImpl(LeadService leadService,
                               LeadActionService leadActionService,
                               LeadActionRepository leadActionRepository) {
        this.leadService = leadService;
        this.leadActionService = leadActionService;
        this.leadActionRepository = leadActionRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public PipelineBoard getPipelineBoard(int userId, boolean manager, Pageable pageable) {
        Page<Lead> visibleLeads = manager
                ? leadService.findAll(pageable)
                : leadService.findAssignedLeads(userId, pageable);

        Map<PipelineStage, List<Lead>> board = new EnumMap<>(PipelineStage.class);
        for (PipelineStage stage : PipelineStage.values()) {
            board.put(stage, new ArrayList<>());
        }
        for (Lead lead : visibleLeads.getContent()) {
            PipelineStage stage = lead.getPipelineStage();
            if (stage == null) {
                throw new IllegalStateException("Lead " + lead.getLeadId()
                        + " has no pipeline stage. Apply the pipeline migration before using the board.");
            }
            board.get(stage).add(lead);
        }
        return new PipelineBoard(visibleLeads, board);
    }

    @Override
    @Transactional(readOnly = true)
    public PipelineStage getPipelineStage(int leadId, int userId, boolean manager) {
        Lead lead = getAuthorizedLead(leadId, userId, manager);
        if (lead.getPipelineStage() == null) {
            throw new IllegalStateException("Lead " + leadId
                    + " has no pipeline stage. Apply the pipeline migration before using the board.");
        }
        return lead.getPipelineStage();
    }

    @Override
    @Transactional
    public void moveLead(int leadId, String destinationStage, int userId, boolean manager) {
        PipelineStage nextStage = PipelineStage.fromValue(destinationStage);
        Lead lead = getAuthorizedLead(leadId, userId, manager);
        PipelineStage previousStage = lead.getPipelineStage();
        if (previousStage == null) {
            throw new IllegalStateException("Lead " + leadId
                    + " has no pipeline stage. Apply the pipeline migration before moving leads.");
        }
        if (previousStage == nextStage) {
            return;
        }

        String actionText = STAGE_CHANGE_PREFIX + previousStage.name() + " to " + nextStage.name();
        if (actionText.length() > ACTION_COLUMN_LIMIT) {
            throw new IllegalArgumentException("Pipeline stage history message exceeds the LeadAction column size");
        }

        lead.setPipelineStage(nextStage);
        leadService.save(lead);

        LeadAction action = new LeadAction();
        action.setLead(lead);
        action.setTimestamp(LocalDateTime.now());
        action.setAction(actionText);
        leadActionService.save(action);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeadAction> getStageHistory(int leadId, int userId, boolean manager) {
        getAuthorizedLead(leadId, userId, manager);
        return leadActionRepository.findByLead_LeadIdOrderByTimestampAscIdAsc(leadId).stream()
                .filter(action -> action.getAction() != null
                        && action.getAction().startsWith(STAGE_CHANGE_PREFIX))
                .toList();
    }

    private Lead getAuthorizedLead(int leadId, int userId, boolean manager) {
        Lead lead = leadService.findByLeadId(leadId);
        if (lead == null) {
            throw new IllegalArgumentException("Lead not found");
        }
        if (!manager) {
            User assignedEmployee = lead.getEmployee();
            if (assignedEmployee == null || !Objects.equals(assignedEmployee.getId(), userId)) {
                throw new AccessDeniedException("You are not authorized to access this lead");
            }
        }
        return lead;
    }
}
