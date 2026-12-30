package site.easy.to.build.crm.service.ticket;

/** Module 3, UC-13 Auto-Escalate Overdue Tickets. */
public interface OverdueTicketService {

    /**
     * Escalates all overdue tickets and emails the staff. Problems are logged, never thrown.
     * @return how many tickets were escalated
     */
    int escalateOverdueTickets();
}
