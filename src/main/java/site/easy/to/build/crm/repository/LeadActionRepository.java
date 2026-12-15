package site.easy.to.build.crm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.LeadAction;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface LeadActionRepository extends JpaRepository<LeadAction, Integer> {
    List<LeadAction> findByLead_LeadIdOrderByTimestampAscIdAsc(int leadId);

    @Query("select max(action.timestamp) from LeadAction action " +
            "where action.lead.leadId = :leadId and action.timestamp is not null")
    LocalDateTime findMostRecentTimestampByLeadId(@Param("leadId") int leadId);
}
