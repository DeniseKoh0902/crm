package site.easy.to.build.crm.service.contract;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.ContractApproval;
import site.easy.to.build.crm.repository.ContractApprovalRepository;
import site.easy.to.build.crm.repository.ContractRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class ContractApprovalServiceImpl implements ContractApprovalService {

    private static final String DRAFT = "draft";
    private static final String PENDING = "pending-approval";
    private static final String REJECTED = "rejected";
    private static final String ACTIVE = "active";
    private static final int MAX_REASON = 500;

    /** The status rules: current status -> allowed next statuses. An edit is handled in saveEdited. */
    private static final Map<String, List<String>> ALLOWED = Map.of(
            DRAFT, List.of(PENDING, "canceled"),
            PENDING, List.of(ACTIVE, REJECTED),
            REJECTED, List.of(PENDING, "canceled"),
            ACTIVE, List.of("canceled", "archived"),
            "expired", List.of("archived"),
            "canceled", List.of("archived"),
            "archived", List.of());

    private final ContractRepository contractRepository;
    private final ContractApprovalRepository approvalRepository;

    public ContractApprovalServiceImpl(ContractRepository contractRepository, ContractApprovalRepository approvalRepository) {
        this.contractRepository = contractRepository;
        this.approvalRepository = approvalRepository;
    }

    @Override
    @Transactional
    public void submit(int contractId) {
        Contract contract = require(contractId);
        checkAllowed(contract.getStatus(), PENDING);
        List<String> problems = findProblems(contract);
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException("The contract cannot be submitted. " + String.join(" ", problems));
        }
        changeStatus(contract, PENDING, null);
    }

    @Override
    @Transactional
    public void decide(int contractId, boolean approved, String reason) {
        if (approved) {
            approve(contractId);
        } else {
            reject(contractId, reason);
        }
    }

    private void approve(int contractId) {
        Contract contract = require(contractId);
        checkAllowed(contract.getStatus(), ACTIVE);
        LocalDate end = toDate(contract.getEndDate());
        if (end == null || !end.isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("The end date has passed. Reject the contract so that it can be corrected.");
        }
        changeStatus(contract, ACTIVE, null);
    }

    private void reject(int contractId, String reason) {
        if (isBlank(reason)) {
            throw new IllegalArgumentException("Please give a reason for the rejection.");
        }
        if (reason.trim().length() > MAX_REASON) {
            throw new IllegalArgumentException("The reason cannot be longer than " + MAX_REASON + " characters.");
        }
        Contract contract = require(contractId);
        checkAllowed(contract.getStatus(), REJECTED);
        changeStatus(contract, REJECTED, reason.trim());
    }

    @Override
    @Transactional
    public void close(int contractId, String newStatus) {
        Contract contract = require(contractId);
        if (!getCloseOptions(contract.getStatus()).contains(newStatus)) {
            throw new IllegalArgumentException("A contract that is " + label(contract.getStatus()) + " cannot be closed this way.");
        }
        changeStatus(contract, newStatus, null);
    }

    @Override
    @Transactional
    public Contract saveEdited(Contract contract) {
        String oldStatus = require(contract.getContractId()).getStatus();
        if (!isEditable(oldStatus)) {
            throw new IllegalArgumentException("A contract that is " + label(oldStatus) + " cannot be edited.");
        }
        String newStatus = REJECTED.equals(oldStatus) ? REJECTED : DRAFT;
        contract.setStatus(newStatus);
        Contract saved = contractRepository.save(contract);
        if (!newStatus.equals(oldStatus)) {
            addHistory(contract.getContractId(), oldStatus, newStatus, "Edited, so it needs a new approval");
        }
        return saved;
    }

    @Override
    public boolean isEditable(String status) {
        return DRAFT.equals(status) || REJECTED.equals(status) || ACTIVE.equals(status) || "expired".equals(status);
    }

    @Override
    public List<String> getCloseOptions(String status) {
        return allowedFrom(status).stream().filter(s -> s.equals("canceled") || s.equals("archived")).toList();
    }

    @Override
    public List<Contract> findPendingApproval() {
        return contractRepository.findByStatusOrderByContractIdAsc(PENDING);
    }

    @Override
    public List<ContractApproval> history(int contractId) {
        return approvalRepository.findByContractIdOrderByCreatedAtDescIdDesc(contractId);
    }

    /** Everything that is missing or wrong, so the employee can correct it in one go. */
    private static List<String> findProblems(Contract contract) {
        List<String> problems = new ArrayList<>();
        if (isBlank(contract.getSubject())) {
            problems.add("The subject is missing.");
        }
        if (contract.getCustomer() == null) {
            problems.add("The customer is missing.");
        }
        if (contract.getAmount() == null || contract.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            problems.add("The amount must be more than 0.");
        }
        LocalDate start = toDate(contract.getStartDate());
        LocalDate end = toDate(contract.getEndDate());
        if (start == null) {
            problems.add("The start date is missing or not valid.");
        }
        if (end == null) {
            problems.add("The end date is missing or not valid.");
        } else if (!end.isAfter(LocalDate.now())) {
            problems.add("The end date must be in the future.");
        } else if (start != null && !end.isAfter(start)) {
            problems.add("The end date must be after the start date.");
        }
        return problems;
    }

    private Contract require(int contractId) {
        Contract contract = contractRepository.findByContractId(contractId);
        if (contract == null) {
            throw new IllegalArgumentException("Contract not found.");
        }
        return contract;
    }

    private static void checkAllowed(String from, String to) {
        if (!allowedFrom(from).contains(to)) {
            throw new IllegalArgumentException("A contract that is " + label(from) + " cannot become " + label(to) + ".");
        }
    }

    private static List<String> allowedFrom(String status) {
        return status == null ? List.of() : ALLOWED.getOrDefault(status, List.of());
    }

    private void changeStatus(Contract contract, String newStatus, String reason) {
        int id = contract.getContractId();
        String oldStatus = contract.getStatus();
        if (contractRepository.changeStatus(id, oldStatus, newStatus) == 0) {
            throw new IllegalArgumentException("Somebody else has just changed this contract. Please check it and try again.");
        }
        addHistory(id, oldStatus, newStatus, reason);
    }

    private void addHistory(int contractId, String oldStatus, String newStatus, String reason) {
        approvalRepository.save(new ContractApproval(contractId, oldStatus, newStatus, loggedInUser(), reason, LocalDateTime.now()));
    }

    /** The username, or the email address after a Google login. */
    private static String loggedInUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            throw new IllegalStateException("Nobody is logged in.");
        }
        if (authentication.getPrincipal() instanceof OAuth2User googleUser && googleUser.getAttribute("email") != null) {
            return googleUser.getAttribute("email");
        }
        return authentication.getName();
    }

    private static LocalDate toDate(String date) {
        try {
            return date == null ? null : LocalDate.parse(date);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String label(String status) {
        return status == null ? "without a status" : status.replace('-', ' ');
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
