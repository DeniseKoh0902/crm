package site.easy.to.build.crm.service.contract;

import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.ContractApproval;
import site.easy.to.build.crm.entity.Customer;

import java.util.List;

public interface ContractService {
    public Contract findByContractId(int id);

    public List<Contract> findAll();

    public List<Contract> getCustomerContracts(int customerId);

    public List<Contract> getEmployeeCreatedContracts(int userId);

    public Contract save(Contract contract);

    public void delete(Contract contract);

    public List<Contract> getRecentContracts(int userId, int limit);

    public List<Contract> getRecentCustomerContracts(int customerId, int limit);

    public long countByCustomerId(int customerId);

    public long countByUserId(int userId);

    public void deleteAllByCustomer(Customer customer);

    /** Gives every contract of one customer to another customer and returns how many were moved (UC-3 merge). */
    int moveToCustomer(Customer from, Customer to);

    /** The contract linked to this lead, or null if there is none. */
    public Contract findByLeadId(int leadId);

    /**
     * Sends a draft or rejected contract to the managers, after checking that it is complete.
     * This and the methods below throw IllegalArgumentException if the change is not allowed;
     * the message can be shown to the user.
     */
    void submitForApproval(int contractId, int userId);

    /** Approves a contract that is pending approval. It becomes active. */
    void approveContract(int contractId, int managerId);

    /** Rejects a contract that is pending approval. The reason is required, at most 500 characters. */
    void rejectContract(int contractId, int managerId, String reason);

    /** Cancels or archives a contract (newStatus is "canceled" or "archived"). */
    void closeContract(int contractId, String newStatus, int userId);

    /** Saves an edited contract. An approved or expired contract becomes a draft again, so it needs a new approval. */
    Contract saveEdited(Contract contract, int userId);

    /** False while a manager is deciding, and after the contract is canceled or archived. */
    boolean isEditable(String status);

    /** "canceled" and/or "archived", if the contract can be closed from this status. */
    List<String> getCloseOptions(String status);

    List<Contract> findPendingApproval();

    /** Approval steps of a contract, newest first. */
    List<ContractApproval> getApprovalHistory(int contractId);
}
