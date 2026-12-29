package site.easy.to.build.crm.service.ticket;

import site.easy.to.build.crm.entity.TicketStatusHistory;

import java.util.List;

/** Module 3, UC-11 Control Ticket Status Changes and UC-11.1 Record Status History. */
public interface TicketStatusService {

    /** Statuses a ticket may move to from this status. Empty if no change is allowed. */
    List<String> getAllowedNextStatuses(String status);

    /**
     * Changes the status and records it in the history, both or neither.
     * @param changedBy a username, or "System" for automatic changes
     * @param note optional, at most 500 characters
     * @return the saved history entry
     * @throws IllegalArgumentException if the change is not allowed; the message can be shown to the user
     */
    TicketStatusHistory changeStatus(int ticketId, String newStatus, String changedBy, String note);

    /** Status changes of a ticket, newest first. */
    List<TicketStatusHistory> getHistory(int ticketId);
}
