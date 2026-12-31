package site.easy.to.build.crm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.ContractApproval;

import java.util.List;

/** Module 4 contract approval history data. */
@Repository
public interface ContractApprovalRepository extends JpaRepository<ContractApproval, Long> {

    /** Newest first. The id decides the order of changes made in the same second. */
    List<ContractApproval> findByContractIdOrderByCreatedAtDescIdDesc(int contractId);
}
