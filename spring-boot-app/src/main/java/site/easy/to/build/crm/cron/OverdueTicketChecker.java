package site.easy.to.build.crm.cron;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import site.easy.to.build.crm.service.ticket.OverdueTicketService;

/** Starts the check for overdue tickets every 15 minutes (Module 3, UC-13 Auto-Escalate Overdue Tickets). */
@Component
public class OverdueTicketChecker {

    private final OverdueTicketService overdueTicketService;

    public OverdueTicketChecker(OverdueTicketService overdueTicketService) {
        this.overdueTicketService = overdueTicketService;
    }

    // The environment variable SLA_CHECK_CRON can change the time
    @Scheduled(cron = "${sla.check.cron:0 0/15 * * * *}")
    public void checkOverdueTickets() {
        overdueTicketService.escalateOverdueTickets();
    }
}
