package site.easy.to.build.crm.service.ticket;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.TicketStatusHistory;
import site.easy.to.build.crm.repository.TicketRepository;
import site.easy.to.build.crm.repository.TicketStatusHistoryRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class TicketStatusServiceImpl implements TicketStatusService {

    private static final int MAX_NOTE = 500;

    /** The status rules: current status -> allowed next statuses. */
    private static final Map<String, List<String>> ALLOWED = Map.of(
            "open", List.of("assigned", "in-progress", "on-hold", "escalated", "closed"),
            "assigned", List.of("in-progress", "on-hold", "escalated"),
            "in-progress", List.of("on-hold", "pending-customer-response", "resolved", "escalated"),
            "on-hold", List.of("in-progress", "escalated"),
            "pending-customer-response", List.of("in-progress", "resolved", "closed"),
            "escalated", List.of("in-progress", "resolved"),
            "resolved", List.of("closed", "reopened"),
            "reopened", List.of("assigned", "in-progress", "escalated"),
            "closed", List.of("reopened", "archived"),
            "archived", List.of());

    private final TicketRepository ticketRepository;
    private final TicketStatusHistoryRepository historyRepository;

    public TicketStatusServiceImpl(TicketRepository ticketRepository, TicketStatusHistoryRepository historyRepository) {
        this.ticketRepository = ticketRepository;
        this.historyRepository = historyRepository;
    }

    @Override
    public List<String> getAllowedNextStatuses(String status) {
        return status == null ? List.of() : ALLOWED.getOrDefault(status, List.of());
    }

    @Override
    @Transactional
    public TicketStatusHistory changeStatus(int ticketId, String newStatus, String changedBy, String note) {
        if (isBlank(newStatus)) {
            throw new IllegalArgumentException("Please select a new status.");
        }
        if (isBlank(changedBy)) {
            throw new IllegalArgumentException("Changed by is required.");
        }
        String cleanNote = isBlank(note) ? null : note.trim();
        if (cleanNote != null && cleanNote.length() > MAX_NOTE) {
            throw new IllegalArgumentException("The note cannot be longer than " + MAX_NOTE + " characters.");
        }

        Ticket ticket = ticketRepository.findByTicketId(ticketId);
        if (ticket == null) {
            throw new IllegalArgumentException("Ticket not found.");
        }
        String oldStatus = ticket.getStatus();
        if (!getAllowedNextStatuses(oldStatus).contains(newStatus)) {
            throw new IllegalArgumentException("A ticket cannot change from " + oldStatus + " to " + newStatus + ".");
        }

        ticket.setStatus(newStatus);
        ticketRepository.save(ticket);

        TicketStatusHistory entry = new TicketStatusHistory(
                ticketId, oldStatus, newStatus, changedBy.trim(), cleanNote, LocalDateTime.now());
        historyRepository.save(entry);
        return entry;
    }

    @Override
    public List<TicketStatusHistory> getHistory(int ticketId) {
        return historyRepository.findByTicketIdOrderByCreatedAtDescIdDesc(ticketId);
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
