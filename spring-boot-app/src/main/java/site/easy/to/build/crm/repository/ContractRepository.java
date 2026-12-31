package site.easy.to.build.crm.repository;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.Customer;

import java.util.List;

@Repository
public interface ContractRepository extends JpaRepository<Contract, Integer> {
    public Contract findByContractId(int contractId);

    public List<Contract> findByUserId(int userId);

    public List<Contract> findByCustomerCustomerId(int customerId);

    public List<Contract> findByUserIdOrderByCreatedAtDesc(int userId, Pageable pageable);

    List<Contract> findByCustomerCustomerIdAndStatusIn(int customerId, List<String> statuses);

    List<Contract> findByCustomerCustomerIdAndStatusInOrderByCreatedAtDesc(int customerId, List<String> statuses, Pageable pageable);

    long countByUserId(int userId);

    long countByCustomerCustomerIdAndStatusIn(int customerId, List<String> statuses);

    void deleteAllByCustomer(Customer customer);

    /** Changes only the customer, so old records that no longer pass the Contract validation can still be moved. */
    @Modifying(flushAutomatically = true)
    @Query("update Contract r set r.customer = :to where r.customer = :from")
    int moveToCustomer(@Param("from") Customer from, @Param("to") Customer to);

    List<Contract> findByStatusOrderByContractIdAsc(String status);

    /**
     * Changes only the status, and only if nobody changed it in the meantime. Returns 0 if somebody did.
     * An update query, because saving the whole contract fails its validation once the start date has passed.
     */
    @Modifying(flushAutomatically = true)
    @Query("update Contract c set c.status = :to where c.contractId = :id and c.status = :from")
    int changeStatus(@Param("id") int contractId, @Param("from") String from, @Param("to") String to);

    @Query("select c from Contract c where c.lead.leadId = :leadId")
    Contract findByLeadId(@Param("leadId") int leadId);
}
