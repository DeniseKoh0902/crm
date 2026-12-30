package site.easy.to.build.crm.service.ticket;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.TicketSla;
import site.easy.to.build.crm.entity.TicketStatusHistory;
import site.easy.to.build.crm.repository.TicketRepository;
import site.easy.to.build.crm.repository.TicketSlaRepository;
import site.easy.to.build.crm.repository.TicketStatusHistoryRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class EscalationServiceImpl implements EscalationService {

    private static final String SYSTEM = "System";
    private static final String ESCALATED = "escalated";
    private static final List<String> NOT_ESCALATED_FROM = List.of("resolved", "closed", "archived", ESCALATED);

    private final TicketRepository ticketRepository;
    private final TicketSlaRepository slaRepository;
    private final TicketStatusHistoryRepository historyRepository;
    private final Clock clock;

    @Autowired
    public EscalationServiceImpl(TicketRepository ticketRepository, TicketSlaRepository slaRepository,
                                 TicketStatusHistoryRepository historyRepository) {
        this(ticketRepository, slaRepository, historyRepository, Clock.systemDefaultZone());
    }

    /** For tests, which pass a clock that stands still. */
    EscalationServiceImpl(TicketRepository ticketRepository, TicketSlaRepository slaRepository,
                          TicketStatusHistoryRepository historyRepository, Clock clock) {
        this.ticketRepository = ticketRepository;
        this.slaRepository = slaRepository;
        this.historyRepository = historyRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public EscalatedTicket escalateIfOverdue(int ticketId) {
        // Lock first, so that everything read after this line is up to date
        Ticket ticket = ticketRepository.findAndLockByTicketId(ticketId);
        if (ticket == null) {
            return null;    // deleted in the meantime
        }
        // Without fractions of a second, like the datetime columns
        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime deadline = slaRepository.findById(ticketId).map(TicketSla::getDeadline).orElse(null);
        if (!isOverdue(ticket, deadline, now)) {
            return null;
        }

        // Does not use changeStatus, because only the system may escalate from every unfinished status
        String oldStatus = ticket.getStatus();
        ticket.setStatus(ESCALATED);
        ticketRepository.save(ticket);
        historyRepository.save(new TicketStatusHistory(
                ticketId, oldStatus, ESCALATED, SYSTEM, "SLA deadline passed", now));
        return new EscalatedTicket(ticket, deadline);
    }

    /** The same rules as TicketSlaRepository.findOverdueTicketIds. */
    private boolean isOverdue(Ticket ticket, LocalDateTime deadline, LocalDateTime now) {
        return deadline != null
                && deadline.isBefore(now)
                && !NOT_ESCALATED_FROM.contains(ticket.getStatus())
                && !historyRepository.existsByTicketIdAndChangedByAndNewStatusAndCreatedAtGreaterThanEqual(
                        ticket.getTicketId(), SYSTEM, ESCALATED, deadline);
    }
}
