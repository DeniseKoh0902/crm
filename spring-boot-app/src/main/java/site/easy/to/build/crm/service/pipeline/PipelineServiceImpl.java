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
import site.easy.to.build.crm.repository.LeadRepository;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.lead.LeadActionService;
import site.easy.to.build.crm.service.lead.LeadService;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class PipelineServiceImpl implements PipelineService {
    private static final int ACTION_COLUMN_LIMIT = 255;
    private static final String STAGE_CHANGE_PREFIX = "Pipeline stage changed from ";
    private static final String OUTCOME_CHANGE_PREFIX = "Outcome changed ";
    private static final String LOST_REASON_UPDATE_PREFIX = "Lost reason updated: ";
    private static final int LOST_REASON_MAX_LENGTH = 200;
    static final String CONTRACT_LINKED_NO_STAGE_CHANGE = "A lead linked to a contract cannot change pipeline stage.";
    static final String CONTRACT_LINKED_NO_LOST = "A lead linked to a contract cannot be marked LOST.";

    private final LeadService leadService;
    private final LeadActionService leadActionService;
    private final LeadActionRepository leadActionRepository;
    private final LeadRepository leadRepository;
    private final ContractService contractService;

    public PipelineServiceImpl(LeadService leadService,
                               LeadActionService leadActionService,
                               LeadActionRepository leadActionRepository,
                               LeadRepository leadRepository,
                               ContractService contractService) {
        this.leadService = leadService;
        this.leadActionService = leadActionService;
        this.leadActionRepository = leadActionRepository;
        this.leadRepository = leadRepository;
        this.contractService = contractService;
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
        // CL-7: the board labels contract-linked leads and hides their move controls.
        // One lookup per visible lead (at most one page) through the M4 ContractService interface.
        Set<Integer> contractLinkedLeadIds = new HashSet<>();
        for (Lead lead : visibleLeads.getContent()) {
            if (contractService.hasContractForLead(lead.getLeadId())) {
                contractLinkedLeadIds.add(lead.getLeadId());
            }
            PipelineStage stage = lead.getPipelineStage();
            if (stage == null) {
                throw new IllegalStateException("Lead " + lead.getLeadId()
                        + " has no pipeline stage. Apply the pipeline migration before using the board.");
            }
            board.get(stage).add(lead);
        }
        return new PipelineBoard(visibleLeads, board, Set.copyOf(contractLinkedLeadIds));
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
        Lead lead = getAuthorizedLead(leadId, userId, manager, true);
        if (nextStage == PipelineStage.WON || nextStage == PipelineStage.LOST) {
            throw new IllegalArgumentException("Use the lead outcome controls to mark a lead WON or LOST");
        }
        PipelineStage previousStage = lead.getPipelineStage();
        if (previousStage == null) {
            throw new IllegalStateException("Lead " + leadId
                    + " has no pipeline stage. Apply the pipeline migration before moving leads.");
        }
        if (previousStage == nextStage) {
            return;
        }
        // CL-2: no ordinary stage transition for a contract-linked lead (converted or legacy).
        if (contractService.hasContractForLead(leadId)) {
            throw new IllegalArgumentException(CONTRACT_LINKED_NO_STAGE_CHANGE);
        }

        String actionText = STAGE_CHANGE_PREFIX + previousStage.name() + " to " + nextStage.name();
        if (actionText.length() > ACTION_COLUMN_LIMIT) {
            throw new IllegalArgumentException("Pipeline stage history message exceeds the LeadAction column size");
        }

        lead.setPipelineStage(nextStage);
        if (previousStage == PipelineStage.LOST) {
            lead.setLostReason(null);
        }
        leadService.save(lead);

        LeadAction action = new LeadAction();
        action.setLead(lead);
        action.setTimestamp(LocalDateTime.now());
        action.setAction(actionText);
        leadActionService.save(action);
    }

    @Override
    @Transactional
    public void updateOutcome(int leadId, PipelineStage outcome, String lostReason, int userId, boolean manager) {
        Lead lead = getAuthorizedLead(leadId, userId, manager, true);
        if (outcome != PipelineStage.WON && outcome != PipelineStage.LOST) {
            throw new IllegalArgumentException("Outcome must be WON or LOST");
        }

        String normalizedReason = null;
        if (outcome == PipelineStage.LOST) {
            normalizedReason = lostReason == null ? null : lostReason.trim();
            if (normalizedReason == null || normalizedReason.isEmpty()) {
                throw new IllegalArgumentException("A lost reason is required");
            }
            if (normalizedReason.length() > LOST_REASON_MAX_LENGTH) {
                throw new IllegalArgumentException("Lost reason must be 200 characters or fewer");
            }
        }

        PipelineStage previousStage = lead.getPipelineStage();
        if (previousStage == null) {
            throw new IllegalStateException("Lead " + leadId
                    + " has no pipeline stage. Apply the pipeline migration before updating its outcome.");
        }
        // CL-1: a contract-linked lead can never be marked LOST, whatever its current stage.
        // CL-8 (marking a legacy contract-linked lead WON) is pending decision G7 and is left unchanged.
        if (outcome == PipelineStage.LOST && contractService.findByLeadId(leadId) != null) {
            throw new IllegalArgumentException(CONTRACT_LINKED_NO_LOST);
        }
        if (previousStage == outcome && Objects.equals(lead.getLostReason(), normalizedReason)) {
            return;
        }

        String actionText;
        if (previousStage == outcome && outcome == PipelineStage.LOST) {
            actionText = LOST_REASON_UPDATE_PREFIX + normalizedReason;
        } else {
            actionText = OUTCOME_CHANGE_PREFIX + previousStage.name() + " -> " + outcome.name();
            if (outcome == PipelineStage.LOST) {
                actionText += "; reason: " + normalizedReason;
            }
        }
        if (actionText.length() > ACTION_COLUMN_LIMIT) {
            throw new IllegalArgumentException("Outcome history message exceeds the LeadAction column size");
        }

        lead.setPipelineStage(outcome);
        lead.setLostReason(normalizedReason);
        leadService.save(lead);
        saveHistory(lead, actionText);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeadAction> getStageHistory(int leadId, int userId, boolean manager) {
        getAuthorizedLead(leadId, userId, manager);
        return leadActionRepository.findByLead_LeadIdOrderByTimestampAscIdAsc(leadId).stream()
                .filter(action -> action.getAction() != null
                        && (action.getAction().startsWith(STAGE_CHANGE_PREFIX)
                        || action.getAction().startsWith(OUTCOME_CHANGE_PREFIX)
                        || action.getAction().startsWith(LOST_REASON_UPDATE_PREFIX)))
                .toList();
    }

    private Lead getAuthorizedLead(int leadId, int userId, boolean manager) {
        return getAuthorizedLead(leadId, userId, manager, false);
    }

    private Lead getAuthorizedLead(int leadId, int userId, boolean manager, boolean lockForUpdate) {
        Lead lead = lockForUpdate
                ? leadRepository.findByLeadIdForUpdate(leadId)
                : leadService.findByLeadId(leadId);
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

    private void saveHistory(Lead lead, String actionText) {
        LeadAction action = new LeadAction();
        action.setLead(lead);
        action.setTimestamp(LocalDateTime.now());
        action.setAction(actionText);
        leadActionService.save(action);
    }
}
