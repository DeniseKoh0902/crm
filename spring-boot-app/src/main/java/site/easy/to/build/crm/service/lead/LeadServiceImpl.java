package site.easy.to.build.crm.service.lead;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.repository.LeadRepository;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.LeadAction;
import site.easy.to.build.crm.entity.PipelineStage;
import site.easy.to.build.crm.service.contract.ContractService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;

@Service
public class LeadServiceImpl implements LeadService {

    private static final int BOARD_PAGE_SIZE = 50;
    private static final int MAX_HISTORY_LENGTH = 255;
    private static final int MAX_REASON_LENGTH = 200;

    private final LeadRepository leadRepository;
    private final LeadActionService leadActionService;
    private final ContractService contractService;
    private final LeadScoringService leadScoringService;

    public LeadServiceImpl(LeadRepository leadRepository, LeadActionService leadActionService, ContractService contractService,
                           LeadScoringService leadScoringService) {
        this.leadRepository = leadRepository;
        this.leadActionService = leadActionService;
        this.contractService = contractService;
        this.leadScoringService = leadScoringService;
    }

    @Override
    public Lead findByLeadId(int id) {
        return leadRepository.findByLeadId(id);
    }

    @Override
    public List<Lead> findAll() {
        return leadRepository.findAll();
    }

    @Override
    public List<Lead> findAssignedLeads(int userId) {
        return leadRepository.findByEmployeeId(userId);
    }

    @Override
    public List<Lead> findCreatedLeads(int userId) {
        return leadRepository.findByManagerId(userId);
    }

    @Override
    public Lead findByMeetingId(String meetingId){
        return leadRepository.findByMeetingId(meetingId);
    }
    @Override
    @Transactional
    public Lead save(Lead lead) {
        Lead savedLead = leadRepository.save(lead);
        leadScoringService.calculateScore(savedLead.getLeadId());
        return savedLead;
    }

    @Override
    @Transactional
    public void delete(Lead lead) {
        leadRepository.findForUpdate(lead.getLeadId()); // so that it cannot be converted to a contract at the same time
        if (contractService.findByLeadId(lead.getLeadId()) != null) {
            throw new IllegalArgumentException("A lead linked to a contract cannot be deleted.");
        }
        leadRepository.delete(lead);
    }

    @Override
    public List<Lead> getRecentLeadsByEmployee(int employeeId, int limit) {
        Pageable pageable = PageRequest.of(0, limit);
        return leadRepository.findByEmployeeIdOrderByCreatedAtDesc(employeeId, pageable);
    }

    @Override
    public List<Lead> getRecentCustomerLeads(int customerId, int limit) {
        Pageable pageable = PageRequest.of(0,limit);
        return leadRepository.findByCustomerCustomerIdOrderByCreatedAtDesc(customerId, pageable);
    }

    @Override
    public void deleteAllByCustomer(Customer customer) {
        leadRepository.deleteAllByCustomer(customer);
    }

    @Override
    public List<Lead> getRecentLeads(int managerId, int limit) {
        Pageable pageable = PageRequest.of(0, limit);
        return leadRepository.findByManagerIdOrderByCreatedAtDesc(managerId, pageable);
    }

    @Override
    public List<Lead> getCustomerLeads(int customerId) {
        return leadRepository.findByCustomerCustomerId(customerId);
    }

    @Override
    public long countByEmployeeId(int employeeId) {
        return leadRepository.countByEmployeeId(employeeId);
    }

    @Override
    public long countByManagerId(int managerId) {
        return leadRepository.countByManagerId(managerId);
    }

    @Override
    public long countByCustomerId(int customerId) {
        return leadRepository.countByCustomerCustomerId(customerId);
    }

    @Override
    public Page<Lead> findPipelineLeads(int userId, boolean manager, int page) {
        long leads = manager ? leadRepository.count() : leadRepository.countByEmployeeId(userId);
        int lastPage = (int) Math.max(1, (leads + BOARD_PAGE_SIZE - 1) / BOARD_PAGE_SIZE);
        int shownPage = Math.max(1, Math.min(page, lastPage));

        Pageable pageable = PageRequest.of(shownPage - 1, BOARD_PAGE_SIZE, Sort.by("createdAt", "leadId").descending());
        return manager ? leadRepository.findAll(pageable) : leadRepository.findPageByEmployeeId(userId, pageable);
    }

    @Override
    @Transactional
    public void moveStage(int leadId, String stage, int userId, boolean manager) {
        Lead lead = lockLead(leadId, userId, manager);
        PipelineStage newStage = parseStage(stage);
        if (!newStage.isOpen()) {
            throw new IllegalArgumentException("Use the lead outcome controls to mark a lead as won or lost.");
        }
        PipelineStage oldStage = lead.getPipelineStage();
        if (newStage == oldStage) {
            return;
        }
        if (contractService.findByLeadId(leadId) != null) {
            throw new IllegalArgumentException("A lead linked to a contract cannot change pipeline stage.");
        }

        lead.setPipelineStage(newStage);
        if (oldStage == PipelineStage.LOST) {
            lead.setLostReason(null);
        }
        leadRepository.save(lead);
        recordHistory(lead, "Pipeline stage changed from " + oldStage + " to " + newStage);
    }

    @Override
    @Transactional
    public void markOutcome(int leadId, String outcome, String lostReason, int userId, boolean manager) {
        Lead lead = lockLead(leadId, userId, manager);
        boolean lost = PipelineStage.LOST.name().equals(outcome);
        if (!lost && !PipelineStage.WON.name().equals(outcome)) {
            throw new IllegalArgumentException("Invalid lead outcome.");
        }
        String reason = lost ? checkLostReason(lostReason) : null;

        PipelineStage oldStage = lead.getPipelineStage();
        PipelineStage newStage = lost ? PipelineStage.LOST : PipelineStage.WON;
        if (newStage == oldStage && (!lost || reason.equals(lead.getLostReason()))) {
            return;
        }
        if (lost && contractService.findByLeadId(leadId) != null) {
            throw new IllegalArgumentException("A lead linked to a contract cannot be marked LOST.");
        }

        lead.setPipelineStage(newStage);
        lead.setLostReason(reason);
        leadRepository.save(lead);
        if (newStage == oldStage) {
            recordHistory(lead, "Lost reason updated: " + reason);
        } else {
            recordHistory(lead, "Outcome changed " + oldStage + " -> " + newStage + (lost ? "; reason: " + reason : ""));
        }
    }

    @Override
    public Contract prepareContract(int leadId, int userId, boolean manager) {
        Lead lead = checkAccess(leadRepository.findByLeadId(leadId), userId, manager);
        checkConvertible(lead);
        Contract existing = contractService.findByLeadId(leadId);
        if (existing != null) {
            return existing;
        }
        Contract contract = new Contract();
        contract.setSubject(lead.getName());
        contract.setLead(lead);
        contract.setCustomer(lead.getCustomer());
        return contract;
    }

    @Override
    @Transactional
    public Contract convertToContract(int leadId, Contract contract, int userId, boolean manager) {
        Lead lead = lockLead(leadId, userId, manager);
        checkConvertible(lead);
        Contract existing = contractService.findByLeadId(leadId);
        if (existing != null) {
            return existing;
        }
        contract.setLead(lead);
        contract.setCustomer(lead.getCustomer()); // never the customer sent by the browser
        return contractService.save(contract);
    }

    @Override
    public BigDecimal winRate() {
        long won = leadRepository.countByPipelineStage(PipelineStage.WON);
        long closed = won + leadRepository.countByPipelineStage(PipelineStage.LOST);
        if (closed == 0) {
            return null;
        }
        return BigDecimal.valueOf(won * 100).divide(BigDecimal.valueOf(closed), 1, RoundingMode.HALF_UP);
    }

    @Override
    @Transactional
    public int moveToCustomer(int fromCustomerId, int toCustomerId) {
        if (fromCustomerId == toCustomerId) {
            return 0;
        }
        int moved = leadRepository.moveToCustomer(fromCustomerId, toCustomerId);
        leadScoringService.recalculateForCustomer(toCustomerId); // the moved leads now use this customer's phone and email
        return moved;
    }

    // Locks the lead until the transaction ends, so two changes at the same time cannot mix
    private Lead lockLead(int leadId, int userId, boolean manager) {
        return checkAccess(leadRepository.findForUpdate(leadId), userId, manager);
    }

    private Lead checkAccess(Lead lead, int userId, boolean manager) {
        if (lead == null) {
            throw new NoSuchElementException("Lead not found.");
        }
        if (!manager && (lead.getEmployee() == null || lead.getEmployee().getId() != userId)) {
            throw new AccessDeniedException("The lead is not assigned to this employee.");
        }
        return lead;
    }

    private void checkConvertible(Lead lead) {
        if (lead.getPipelineStage() != PipelineStage.WON) {
            throw new IllegalArgumentException("Only a won lead can be converted to a contract.");
        }
        if (lead.getCustomer() == null) {
            throw new IllegalArgumentException("This lead has no customer, so it cannot be converted.");
        }
    }

    private String checkLostReason(String lostReason) {
        String reason = lostReason == null ? "" : lostReason.strip();
        if (reason.isEmpty()) {
            throw new IllegalArgumentException("Please give a reason why the lead was lost.");
        }
        if (reason.length() > MAX_REASON_LENGTH) {
            throw new IllegalArgumentException("The lost reason cannot be longer than " + MAX_REASON_LENGTH + " characters.");
        }
        return reason;
    }

    private PipelineStage parseStage(String stage) {
        for (PipelineStage value : PipelineStage.values()) {
            if (value.name().equals(stage)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Invalid pipeline stage.");
    }

    // Saving the action also recalculates the lead score (UC-7).
    // Runs in the caller's transaction, so if this fails the change to the lead is rolled back too
    private void recordHistory(Lead lead, String text) {
        String action = text.substring(0, Math.min(text.length(), MAX_HISTORY_LENGTH));
        leadActionService.save(new LeadAction(action, LocalDateTime.now(), lead));
    }
}
