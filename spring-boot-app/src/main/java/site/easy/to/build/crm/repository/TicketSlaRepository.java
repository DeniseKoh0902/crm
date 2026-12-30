package site.easy.to.build.crm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.TicketSla;

import java.time.LocalDateTime;
import java.util.List;

/** Module 3 ticket deadlines. */
@Repository
public interface TicketSlaRepository extends JpaRepository<TicketSla, Integer> {

    /** UC-13: unfinished tickets past their deadline that "System" did not escalate for this deadline yet. */
    @Query("""
            select s.ticketId from TicketSla s join Ticket t on t.ticketId = s.ticketId
            where s.deadline < :now
              and t.status not in ('resolved', 'closed', 'archived', 'escalated')
              and not exists (select h.id from TicketStatusHistory h
                              where h.ticketId = s.ticketId and h.changedBy = 'System'
                                and h.newStatus = 'escalated' and h.createdAt >= s.deadline)
            order by s.deadline""")
    List<Integer> findOverdueTicketIds(@Param("now") LocalDateTime now);
}
