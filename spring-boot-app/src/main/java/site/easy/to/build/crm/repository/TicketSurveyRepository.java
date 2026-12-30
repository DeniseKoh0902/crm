package site.easy.to.build.crm.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.TicketSurvey;

import java.util.List;

/** Module 3 satisfaction survey data. */
@Repository
public interface TicketSurveyRepository extends JpaRepository<TicketSurvey, Long> {

    /** The rating of a ticket, or null if it is not rated yet. */
    TicketSurvey findByTicketTicketId(int ticketId);

    /** Newest first. Loads the ticket, customer and employee in the same query. */
    @EntityGraph(attributePaths = {"ticket.customer", "ticket.employee"})
    List<TicketSurvey> findAllByOrderByCreatedAtDescIdDesc();
}
