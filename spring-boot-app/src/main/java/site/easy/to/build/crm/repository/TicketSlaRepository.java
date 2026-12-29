package site.easy.to.build.crm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.TicketSla;

/** Module 3 ticket deadlines. */
@Repository
public interface TicketSlaRepository extends JpaRepository<TicketSla, Integer> {
}
