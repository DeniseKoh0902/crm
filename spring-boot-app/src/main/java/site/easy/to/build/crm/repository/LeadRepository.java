package site.easy.to.build.crm.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.PipelineStage;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface LeadRepository extends JpaRepository<Lead, Integer> {
    public Lead findByLeadId(int id);

    public List<Lead> findByCustomerCustomerId(int customerId);
    public List<Lead> findByManagerId(int userId);

    public List<Lead> findByEmployeeId(int userId);

    Lead findByMeetingId(String meetingId);

    public List<Lead> findByEmployeeIdOrderByCreatedAtDesc(int employeeId, Pageable pageable);

    public List<Lead> findByManagerIdOrderByCreatedAtDesc(int managerId, Pageable pageable);

    public List<Lead> findByCustomerCustomerIdOrderByCreatedAtDesc(int customerId, Pageable pageable);

    long countByEmployeeId(int employeeId);

    long countByManagerId(int managerId);
    long countByCustomerCustomerId(int customerId);

    void deleteAllByCustomer(Customer customer);

    Page<Lead> findPageByEmployeeId(int employeeId, Pageable pageable);

    long countByPipelineStage(PipelineStage stage);

    /** Leads in these stages that should close in the period, including both dates. Loads the customers in the same query. */
    @EntityGraph(attributePaths = "customer")
    List<Lead> findByPipelineStageInAndExpectedCloseDateBetweenOrderByExpectedCloseDateAscLeadIdAsc(
            Collection<PipelineStage> stages, LocalDate from, LocalDate to);

    /** Reads the lead and locks its row until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Lead l where l.leadId = :leadId")
    Lead findForUpdate(@Param("leadId") int leadId);

    /** Reads the next leads in ID order and locks their rows until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Lead l where l.leadId > :afterLeadId order by l.leadId")
    List<Lead> findBatchForUpdate(@Param("afterLeadId") int afterLeadId, Pageable pageable);

    /** Changes only the two score columns. Unsaved changes are written first and loaded entities stay loaded. */
    @Modifying(flushAutomatically = true)
    @Query("update Lead l set l.leadScore = :score, l.scoreUpdatedAt = :time where l.leadId = :leadId")
    void updateScore(@Param("leadId") int leadId, @Param("score") int score, @Param("time") LocalDateTime time);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Lead l set l.customer.customerId = :toCustomerId where l.customer.customerId = :fromCustomerId")
    int moveToCustomer(@Param("fromCustomerId") int fromCustomerId, @Param("toCustomerId") int toCustomerId);
}
