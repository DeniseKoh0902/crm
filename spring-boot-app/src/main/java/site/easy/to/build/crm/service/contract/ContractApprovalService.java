package site.easy.to.build.crm.service.contract;

import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.ContractApproval;

import java.util.List;

/**
 * Module 4, UC-16 Submit Contract for Approval and UC-17 Approve or Reject Contract.
 * The methods that change a contract throw IllegalArgumentException if the change is not allowed;
 * the message can be shown to the user. The history records the logged-in user.
 */
public interface ContractApprovalService {

    /** Sends a draft or rejected contract to the managers, after checking that it is complete (UC-16). */
    void submit(int contractId);

    /**
     * Approves or rejects a contract that is pending approval (UC-17). An approved contract becomes active.
     * @param reason required for a rejection, at most 500 characters; not used for an approval
     */
    void decide(int contractId, boolean approved, String reason);

    /** Cancels or archives a contract (newStatus is "canceled" or "archived"). */
    void close(int contractId, String newStatus);

    /** Saves an edited contract. An approved or expired contract becomes a draft again, so it needs a new approval. */
    Contract saveEdited(Contract contract);

    /** False while a manager is deciding, and after the contract is canceled or archived. */
    boolean isEditable(String status);

    /** "canceled" and/or "archived", if the contract can be closed from this status. */
    List<String> getCloseOptions(String status);

    List<Contract> findPendingApproval();

    /** Approval steps of a contract, newest first. */
    List<ContractApproval> history(int contractId);
}
