package site.easy.to.build.crm.service.ticket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.repository.TicketSlaRepository;
import site.easy.to.build.crm.service.email.EmailService;
import site.easy.to.build.crm.service.ticket.EscalationService.EscalatedTicket;
import site.easy.to.build.crm.service.user.UserService;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Not @Transactional: each ticket has its own transaction in EscalationService, and emails are sent after it. */
@Service
public class OverdueTicketServiceImpl implements OverdueTicketService {

    private static final Logger log = LoggerFactory.getLogger(OverdueTicketServiceImpl.class);
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final TicketSlaRepository slaRepository;
    private final EscalationService escalationService;
    private final UserService userService;
    private final EmailService emailService;
    private final String baseUrl;
    private final Clock clock;

    @Autowired
    public OverdueTicketServiceImpl(TicketSlaRepository slaRepository, EscalationService escalationService,
                                    UserService userService, EmailService emailService,
                                    @Value("${app.base-url}") String baseUrl) {
        this(slaRepository, escalationService, userService, emailService, baseUrl, Clock.systemDefaultZone());
    }

    /** For tests, which pass a clock that stands still. */
    OverdueTicketServiceImpl(TicketSlaRepository slaRepository, EscalationService escalationService,
                             UserService userService, EmailService emailService, String baseUrl, Clock clock) {
        this.slaRepository = slaRepository;
        this.escalationService = escalationService;
        this.userService = userService;
        this.emailService = emailService;
        this.baseUrl = baseUrl;
        this.clock = clock;
    }

    @Override
    public int escalateOverdueTickets() {
        List<Integer> ticketIds;
        try {
            ticketIds = slaRepository.findOverdueTicketIds(LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS));
        } catch (RuntimeException e) {
            log.error("Could not look for overdue tickets. Trying again on the next run.", e);
            return 0;
        }

        int count = 0;
        for (Integer ticketId : ticketIds) {
            try {
                EscalatedTicket escalated = escalationService.escalateIfOverdue(ticketId);
                if (escalated != null) {
                    count++;
                    sendEmails(escalated);
                }
            } catch (RuntimeException e) {
                log.error("Problem with overdue ticket #{}. Continuing with the next one.", ticketId, e);
            }
        }
        log.info("Overdue ticket check finished: {} escalated", count);
        return count;
    }

    private void sendEmails(EscalatedTicket escalated) {
        Ticket ticket = escalated.ticket();
        String subject = "Ticket #" + ticket.getTicketId() + " is overdue and has been escalated";
        String text = subject + ".\n\n"
                + "Subject: " + ticket.getSubject() + "\n"
                + "Priority: " + ticket.getPriority() + "\n"
                + "Customer: " + ticket.getCustomer().getName() + "\n"
                + "Deadline: " + FORMAT.format(escalated.deadline()) + "\n\n"
                + "Open the ticket here:\n"
                + baseUrl + "employee/ticket/show-ticket/" + ticket.getTicketId() + "\n";

        for (String address : getAddresses(ticket.getEmployee())) {
            try {
                emailService.sendText(address, subject, text);
            } catch (Exception e) {
                log.warn("Ticket #{} is escalated, but the email to {} failed: {}",
                        ticket.getTicketId(), address, e.getMessage());
            }
        }
    }

    /** The assigned employee and all active managers. Each address is in the list once. */
    private Collection<String> getAddresses(User employee) {
        List<User> receivers = new ArrayList<>();
        if (employee != null) {
            receivers.add(employee);
        }
        try {
            receivers.addAll(userService.findAll().stream().filter(OverdueTicketServiceImpl::isActiveManager).toList());
        } catch (RuntimeException e) {
            log.error("Could not load the managers. Only the assigned employee gets an email.", e);
        }

        Map<String, String> addresses = new LinkedHashMap<>();
        for (User user : receivers) {
            String email = user.getEmail() == null ? "" : user.getEmail().trim();
            if (!email.isEmpty()) {
                addresses.putIfAbsent(email.toLowerCase(Locale.ROOT), email);
            }
        }
        return addresses.values();
    }

    private static boolean isActiveManager(User user) {
        return "active".equals(user.getStatus())
                && user.getRoles().stream().anyMatch(role -> "ROLE_MANAGER".equals(role.getName()));
    }
}
