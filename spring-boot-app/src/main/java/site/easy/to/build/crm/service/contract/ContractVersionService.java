package site.easy.to.build.crm.service.contract;

import site.easy.to.build.crm.entity.ContractVersion;

import java.util.List;

/**
 * Module 4, UC-18 Manage Contract Versions. A version is saved automatically when a contract is created, edited or restored.
 * compare and restore throw IllegalArgumentException if they are not possible; the message can be shown to the user.
 */
public interface ContractVersionService {

    /** Versions of a contract, newest first. */
    List<ContractVersion> history(int contractId);

    /** Every field in both versions, including the fields that did not change. */
    List<VersionDifference> compare(int contractId, int firstVersion, int secondVersion);

    /**
     * Puts the content of an old version back, as a new version. No version is ever deleted.
     * The contract becomes a draft, so it needs a new approval. Attachments are not changed.
     * If the customer of the old version no longer exists, the contract keeps its current customer.
     */
    void restore(int contractId, int versionNumber);
}
