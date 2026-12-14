package site.easy.to.build.crm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.LeadAction;

import java.util.List;

@Repository
public interface LeadActionRepository extends JpaRepository<LeadAction, Integer> {
    List<LeadAction> findByLead_LeadIdOrderByTimestampAscIdAsc(int leadId);
}
