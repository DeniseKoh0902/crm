package site.easy.to.build.crm.service.lead;

import org.springframework.data.domain.Page;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Lead;

import java.math.BigDecimal;
import java.util.List;

public interface LeadService {
    public Lead findByLeadId(int id);

    public List<Lead> findAll();

    public List<Lead> findAssignedLeads(int userId);

    public List<Lead> findCreatedLeads(int userId);

    public Lead findByMeetingId(String meetingId);

    /** Saves the lead and recalculates its score (UC-7) in one transaction. */
    public Lead save(Lead lead);

    /** @throws IllegalArgumentException with the message to show, if the lead is linked to a contract */
    public void delete(Lead lead);

    public List<Lead> getRecentLeads(int mangerId, int limit);
    public List<Lead> getCustomerLeads(int customerId);

    long countByEmployeeId(int employeeId);

    long countByManagerId(int managerId);
    long countByCustomerId(int customerId);

    List<Lead> getRecentLeadsByEmployee(int employeeId, int limit);
    List<Lead> getRecentCustomerLeads(int customerId, int limit);
    public void deleteAllByCustomer(Customer customer);

    /**
     * One page of the pipeline board, newest lead first. A manager sees all leads, an employee only assigned ones.
     * The first page is 1. A page number outside the range gives the first or the last page.
     */
    Page<Lead> findPipelineLeads(int userId, boolean manager, int page);

    /**
     * Moves a lead to another open stage, records it in the lead history and recalculates its score,
     * in one transaction (UC-6, UC-6.1, UC-7).
     * @throws java.util.NoSuchElementException if the lead does not exist
     * @throws org.springframework.security.access.AccessDeniedException if the user may not act on the lead
     * @throws IllegalArgumentException with the message to show, if the move is not allowed
     */
    void moveStage(int leadId, String stage, int userId, boolean manager);

    /**
     * Marks a lead as WON or LOST, records it in the lead history and recalculates its score,
     * in one transaction (UC-9, UC-6.1, UC-7). Only LOST needs and keeps a reason.
     * @throws java.util.NoSuchElementException if the lead does not exist
     * @throws org.springframework.security.access.AccessDeniedException if the user may not act on the lead
     * @throws IllegalArgumentException with the message to show, if the outcome is not allowed
     */
    void markOutcome(int leadId, String outcome, String lostReason, int userId, boolean manager);

    /**
     * Starts converting a won lead (UC-8). Nothing is saved yet.
     * @return the contract that the lead already has, or a new contract (ID 0) with the subject, customer and lead filled in
     * @throws java.util.NoSuchElementException if the lead does not exist
     * @throws org.springframework.security.access.AccessDeniedException if the user may not act on the lead
     * @throws IllegalArgumentException with the message to show, if the lead cannot be converted
     */
    Contract prepareContract(int leadId, int userId, boolean manager);

    /**
     * Saves the contract of a won lead, linked to the lead and its customer (UC-8). The lead is locked and checked again,
     * so it never gets a second contract. Do not load the lead before this call, or its old values are checked.
     * @return the given contract once saved, or the contract that the lead already had
     * @throws RuntimeException the same exceptions as prepareContract
     */
    Contract convertToContract(int leadId, Contract contract, int userId, boolean manager);

    /** Won leads as a percentage of all won and lost leads, with one decimal, or null if no lead is closed yet (UC-9). */
    BigDecimal winRate();

    /**
     * Moves all leads of one customer to another, recalculates their scores and returns how many were moved.
     * For the customer merge (UC-3).
     * Joins the caller's transaction and clears the loaded entities, so load both customers again afterwards.
     */
    int moveToCustomer(int fromCustomerId, int toCustomerId);
}
