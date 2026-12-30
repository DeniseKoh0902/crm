package site.easy.to.build.crm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.TicketStatusHistory;

import java.time.LocalDateTime;
import java.util.List;

/** Module 3 ticket status history data. */
@Repository
public interface TicketStatusHistoryRepository extends JpaRepository<TicketStatusHistory, Long> {

    /** Newest first. The id decides the order of changes made in the same second. */
    List<TicketStatusHistory> findByTicketIdOrderByCreatedAtDescIdDesc(int ticketId);

    /** UC-13: was the ticket already moved to this status by this person on or after the given time? */
    boolean existsByTicketIdAndChangedByAndNewStatusAndCreatedAtGreaterThanEqual(
            int ticketId, String changedBy, String newStatus, LocalDateTime from);
}
