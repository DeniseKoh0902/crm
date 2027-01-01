package site.easy.to.build.crm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.ContractVersion;

import java.time.LocalDateTime;
import java.util.List;

/** Module 4 contract version data. */
@Repository
public interface ContractVersionRepository extends JpaRepository<ContractVersion, Long> {

    List<ContractVersion> findByContractIdOrderByVersionNumberDesc(int contractId);

    ContractVersion findFirstByContractIdOrderByVersionNumberDesc(int contractId);

    ContractVersion findByContractIdAndVersionNumber(int contractId, int versionNumber);

    /** Adds the next version, unless the content is the same as in the latest one. */
    default void saveIfChanged(Contract contract, String note, String createdBy) {
        ContractVersion latest = findFirstByContractIdOrderByVersionNumberDesc(contract.getContractId());
        if (latest == null || !latest.hasContentOf(contract)) {
            int next = latest == null ? 1 : latest.getVersionNumber() + 1;
            save(new ContractVersion(contract, next, note, createdBy, LocalDateTime.now()));
        }
    }
}
