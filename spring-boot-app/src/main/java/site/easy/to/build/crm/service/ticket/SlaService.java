package site.easy.to.build.crm.service.ticket;

import site.easy.to.build.crm.entity.Ticket;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Module 3, UC-12 Set SLA Deadline. */
public interface SlaService {

    /** Priorities that have SLA hours, most important first. */
    List<String> PRIORITIES = List.of("critical", "urgent", "high", "medium", "low");

    String FINISHED_MESSAGE = "The deadline of a finished ticket cannot be changed.";

    /** Deadline = created time + hours of the priority. */
    void setDeadlineForNewTicket(Ticket ticket);

    /** Deadline = now + hours of the new priority. Does nothing if the priority is still the same. */
    void updateDeadlineAfterPriorityChange(Ticket ticket, String oldPriority);

    /** Deadline = now + hours of the priority if the ticket was reopened. Does nothing for other statuses. */
    void updateDeadlineAfterStatusChange(Ticket ticket, String newStatus);

    /**
     * Sets the deadline by hand and records it in the ticket history, both or neither.
     * @param deadline text from the date and time picker, e.g. 2026-01-15T10:30
     * @throws IllegalArgumentException if it is not allowed; the message can be shown to the user
     */
    void changeDeadline(int ticketId, String deadline, String changedBy);

    /** The deadline, or null if the ticket has none. */
    LocalDateTime getDeadline(int ticketId);

    /** E.g. "2026-01-15 10:30 (Due in 5 h 20 min)", or "No deadline". */
    String getDeadlineText(Ticket ticket);

    /** The same text for many tickets, by ticket id. Uses one query. */
    Map<Integer, String> getDeadlineTexts(List<Ticket> tickets);

    /** True for resolved, closed and archived tickets. */
    boolean isFinished(Ticket ticket);

    /** SLA hours by priority. */
    Map<String, Integer> getHours();

    /**
     * Saves the hours of all priorities, or none if one value is wrong.
     * @throws IllegalArgumentException if a value is wrong; the message can be shown to the user
     */
    void saveHours(Map<String, String> hoursByPriority);
}
