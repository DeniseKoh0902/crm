package site.easy.to.build.crm.service.ticket;

import site.easy.to.build.crm.entity.Ticket;

import java.time.LocalDateTime;

/** Module 3, UC-13: escalates one overdue ticket. */
public interface EscalationService {

    /** The saved ticket and the deadline it missed, for the email. */
    record EscalatedTicket(Ticket ticket, LocalDateTime deadline) {
    }

    /**
     * Locks the ticket, checks again that it is overdue, then saves the status and the history, both or neither.
     * @return null if the ticket is not overdue any more; then nothing is changed
     */
    EscalatedTicket escalateIfOverdue(int ticketId);
}
