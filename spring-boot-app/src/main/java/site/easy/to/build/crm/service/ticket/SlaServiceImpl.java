package site.easy.to.build.crm.service.ticket;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.entity.SlaSetting;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.TicketSla;
import site.easy.to.build.crm.entity.TicketStatusHistory;
import site.easy.to.build.crm.repository.SlaSettingRepository;
import site.easy.to.build.crm.repository.TicketRepository;
import site.easy.to.build.crm.repository.TicketSlaRepository;
import site.easy.to.build.crm.repository.TicketStatusHistoryRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class SlaServiceImpl implements SlaService {

    private static final List<String> FINISHED_STATUSES = Arrays.asList("resolved", "closed", "archived");
    private static final int MAX_HOURS = 720;
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final TicketSlaRepository slaRepository;
    private final SlaSettingRepository settingRepository;
    private final TicketRepository ticketRepository;
    private final TicketStatusHistoryRepository historyRepository;
    private final Clock clock;

    @Autowired
    public SlaServiceImpl(TicketSlaRepository slaRepository, SlaSettingRepository settingRepository,
                          TicketRepository ticketRepository, TicketStatusHistoryRepository historyRepository) {
        this(slaRepository, settingRepository, ticketRepository, historyRepository, Clock.systemDefaultZone());
    }

    /** For tests, which pass a clock that stands still. */
    SlaServiceImpl(TicketSlaRepository slaRepository, SlaSettingRepository settingRepository,
                   TicketRepository ticketRepository, TicketStatusHistoryRepository historyRepository, Clock clock) {
        this.slaRepository = slaRepository;
        this.settingRepository = settingRepository;
        this.ticketRepository = ticketRepository;
        this.historyRepository = historyRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void setDeadlineForNewTicket(Ticket ticket) {
        startSla(ticket, ticket.getCreatedAt());
    }

    @Override
    @Transactional
    public void updateDeadlineAfterPriorityChange(Ticket ticket, String oldPriority) {
        if (!Objects.equals(ticket.getPriority(), oldPriority)) {
            startSla(ticket, now());
        }
    }

    @Override
    @Transactional
    public void updateDeadlineAfterStatusChange(Ticket ticket, String newStatus) {
        if ("reopened".equals(newStatus)) {
            saveDeadline(ticket, now());
        }
    }

    @Override
    @Transactional
    public void changeDeadline(int ticketId, String deadline, String changedBy) {
        Ticket ticket = ticketRepository.findByTicketId(ticketId);
        if (ticket == null) {
            throw new IllegalArgumentException("Ticket not found.");
        }
        if (isFinished(ticket)) {
            throw new IllegalArgumentException(FINISHED_MESSAGE);
        }
        LocalDateTime newDeadline = parseDeadline(deadline);
        if (!newDeadline.isAfter(now())) {
            throw new IllegalArgumentException("The deadline must be in the future.");
        }

        LocalDateTime oldDeadline = getDeadline(ticketId);
        slaRepository.save(new TicketSla(ticketId, newDeadline));

        String oldText = oldDeadline == null ? "none" : FORMAT.format(oldDeadline);
        String note = "SLA deadline changed from " + oldText + " to " + FORMAT.format(newDeadline);
        historyRepository.save(new TicketStatusHistory(
                ticketId, ticket.getStatus(), ticket.getStatus(), changedBy, note, now()));
    }

    @Override
    public LocalDateTime getDeadline(int ticketId) {
        return slaRepository.findById(ticketId).map(TicketSla::getDeadline).orElse(null);
    }

    @Override
    public String getDeadlineText(Ticket ticket) {
        return toText(ticket, getDeadline(ticket.getTicketId()));
    }

    @Override
    public Map<Integer, String> getDeadlineTexts(List<Ticket> tickets) {
        List<Integer> ids = tickets.stream().map(Ticket::getTicketId).toList();
        Map<Integer, LocalDateTime> deadlines = new HashMap<>();
        for (TicketSla sla : slaRepository.findAllById(ids)) {
            deadlines.put(sla.getTicketId(), sla.getDeadline());
        }

        Map<Integer, String> texts = new HashMap<>();
        for (Ticket ticket : tickets) {
            texts.put(ticket.getTicketId(), toText(ticket, deadlines.get(ticket.getTicketId())));
        }
        return texts;
    }

    @Override
    public boolean isFinished(Ticket ticket) {
        return FINISHED_STATUSES.contains(ticket.getStatus());
    }

    @Override
    public Map<String, Integer> getHours() {
        Map<String, Integer> hours = new HashMap<>();
        for (SlaSetting setting : settingRepository.findAll()) {
            hours.put(setting.getPriority(), setting.getHours());
        }
        return hours;
    }

    @Override
    @Transactional
    public void saveHours(Map<String, String> hoursByPriority) {
        // Check every value first, so that one wrong value means nothing is saved
        List<SlaSetting> settings = new ArrayList<>();
        for (String priority : PRIORITIES) {
            settings.add(new SlaSetting(priority, parseHours(hoursByPriority.get(priority))));
        }
        settingRepository.saveAll(settings);
    }

    /** Finished tickets keep the deadline they have. */
    private void startSla(Ticket ticket, LocalDateTime start) {
        if (!isFinished(ticket)) {
            saveDeadline(ticket, start);
        }
    }

    /** Saves start + SLA hours. A priority without SLA hours ("closed") has no deadline, so an old one is removed. */
    private void saveDeadline(Ticket ticket, LocalDateTime start) {
        Optional<SlaSetting> setting = settingRepository.findById(ticket.getPriority());
        if (setting.isPresent()) {
            slaRepository.save(new TicketSla(ticket.getTicketId(), start.plusHours(setting.get().getHours())));
        } else {
            slaRepository.deleteById(ticket.getTicketId());
        }
    }

    private String toText(Ticket ticket, LocalDateTime deadline) {
        if (deadline == null) {
            return "No deadline";
        }
        if (isFinished(ticket)) {
            return FORMAT.format(deadline);
        }
        LocalDateTime now = now();
        String label = deadline.isBefore(now) ? "Overdue by " : "Due in ";
        Duration time = Duration.between(now, deadline).abs();
        return FORMAT.format(deadline) + " (" + label + time.toHours() + " h " + time.toMinutesPart() + " min)";
    }

    private static LocalDateTime parseDeadline(String deadline) {
        try {
            return LocalDateTime.parse(deadline == null ? "" : deadline.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Please choose a date and time.");
        }
    }

    private static int parseHours(String text) {
        String value = text == null ? "" : text.trim();
        if (value.matches("[0-9]{1,3}")) {
            int hours = Integer.parseInt(value);
            if (hours >= 1 && hours <= MAX_HOURS) {
                return hours;
            }
        }
        throw new IllegalArgumentException("SLA hours must be a whole number from 1 to " + MAX_HOURS + ".");
    }

    /** Without fractions of a second, like the datetime columns. */
    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }
}
