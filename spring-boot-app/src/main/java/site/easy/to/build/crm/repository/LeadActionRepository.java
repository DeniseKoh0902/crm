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
    List<LeadAction> findByLeadLeadIdOrderByTimestampAscIdAsc(int leadId);

    /** The time of the newest action of a lead, or null if it has none. */
    @Query("select max(a.timestamp) from LeadAction a where a.lead.leadId = :leadId")
    LocalDateTime findLatestActionTime(@Param("leadId") int leadId);
}
