package site.easy.to.build.crm.service.ticket;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Role;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.repository.TicketSlaRepository;
import site.easy.to.build.crm.service.email.EmailException;
import site.easy.to.build.crm.service.email.EmailService;
import site.easy.to.build.crm.service.ticket.EscalationService.EscalatedTicket;
import site.easy.to.build.crm.service.user.UserService;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Unit tests for Module 3, UC-13: one run and its emails (no database or mail server needed). */
class OverdueTicketServiceImplTest {

    /** The clock always shows this time. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 15, 10, 0);

    private final User employee = user("employee@example.com", "active", "ROLE_EMPLOYEE");
    private final User manager = user("manager@example.com", "active", "ROLE_MANAGER");

    private TicketSlaRepository slaRepository;
    private EscalationService escalationService;
    private UserService userService;
    private EmailService emailService;
    private OverdueTicketServiceImpl service;

    @BeforeEach
    void setUp() {
        slaRepository = mock(TicketSlaRepository.class);
        escalationService = mock(EscalationService.class);
        userService = mock(UserService.class);
        emailService = mock(EmailService.class);
        when(userService.findAll()).thenReturn(List.of(employee, manager));
        Clock clock = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        service = new OverdueTicketServiceImpl(slaRepository, escalationService, userService, emailService,
                "http://localhost:8080/", clock);
    }

    // One run

    @Test
    void nothingOverdueChangesNothing() {
        overdue();

        assertThat(service.escalateOverdueTickets()).isZero();
        verifyNoInteractions(escalationService, userService, emailService);
    }

    @Test
    void oneFailedTicketDoesNotStopTheOthers() throws Exception {
        overdue(1, 2, 3);
        escalated(1, employee);
        when(escalationService.escalateIfOverdue(2)).thenThrow(new IllegalStateException("database error"));
        escalated(3, employee);

        assertThat(service.escalateOverdueTickets()).isEqualTo(2);
        verify(emailService, times(2)).sendText(eq("employee@example.com"), anyString(), anyString());
        verify(emailService, never()).sendText(any(), contains("#2 "), any());
    }

    @Test
    void ticketThatIsNotOverdueAnyMoreIsNotCountedAndGetsNoEmail() {
        overdue(1);     // escalateIfOverdue returns null

        assertThat(service.escalateOverdueTickets()).isZero();
        verifyNoInteractions(emailService);
    }

    @Test
    void failedQueryIsNotThrown() {
        when(slaRepository.findOverdueTicketIds(any())).thenThrow(new IllegalStateException("database is down"));

        assertThat(service.escalateOverdueTickets()).isZero();
        verifyNoInteractions(escalationService, emailService);
    }

    @Test
    void failedEmailKeepsTheTicketEscalatedAndTheOthersGetTheirs() throws Exception {
        overdue(1, 2);
        escalated(1, employee);
        escalated(2, employee);
        doThrow(new EmailException("mail server is down"))
                .when(emailService).sendText(eq("employee@example.com"), anyString(), anyString());

        assertThat(service.escalateOverdueTickets()).isEqualTo(2);
        verify(emailService).sendText(eq("manager@example.com"), contains("#1 "), anyString());
        verify(emailService).sendText(eq("manager@example.com"), contains("#2 "), anyString());
    }

    @Test
    void emailIsSentAfterTheTicketIsSaved() throws Exception {
        overdue(1);
        escalated(1, employee);

        service.escalateOverdueTickets();

        InOrder order = inOrder(escalationService, emailService);
        order.verify(escalationService).escalateIfOverdue(1);
        order.verify(emailService, times(2)).sendText(any(), any(), any());
    }

    @Test
    void employeeStillGetsTheEmailIfTheManagersCannotBeLoaded() throws Exception {
        when(userService.findAll()).thenThrow(new IllegalStateException("database error"));

        assertThat(receiversFor(employee)).containsExactly("employee@example.com");
    }

    // Emails

    @Test
    void employeeAndEveryActiveManagerGetOneEmailEach() throws Exception {
        User secondManager = user("second@example.com", "active", "ROLE_MANAGER");
        User otherEmployee = user("other@example.com", "active", "ROLE_EMPLOYEE");
        when(userService.findAll()).thenReturn(List.of(employee, manager, secondManager, otherEmployee));

        assertThat(receiversFor(employee))
                .containsExactly("employee@example.com", "manager@example.com", "second@example.com");
    }

    @Test
    void ticketWithoutEmployeeGoesToTheManagersOnly() throws Exception {
        assertThat(receiversFor(null)).containsExactly("manager@example.com");
    }

    @Test
    void employeeWhoIsAlsoAManagerGetsOneEmail() throws Exception {
        assertThat(receiversFor(manager)).containsExactly("manager@example.com");
    }

    @Test
    void sameAddressInOtherLettersGetsOneEmail() throws Exception {
        assertThat(receiversFor(user("Manager@Example.com", "active", "ROLE_EMPLOYEE")))
                .containsExactly("Manager@Example.com");
    }

    @Test
    void inactiveAndSuspendedManagersGetNoEmail() throws Exception {
        when(userService.findAll()).thenReturn(List.of(manager,
                user("inactive@example.com", "inactive", "ROLE_MANAGER"),
                user("suspended@example.com", "suspended", "ROLE_MANAGER")));

        assertThat(receiversFor(employee)).containsExactly("employee@example.com", "manager@example.com");
    }

    @Test
    void userWithoutAddressIsSkipped() throws Exception {
        when(userService.findAll()).thenReturn(List.of(user(" ", "active", "ROLE_MANAGER"), manager));

        assertThat(receiversFor(user(null, "active", "ROLE_EMPLOYEE"))).containsExactly("manager@example.com");
    }

    @Test
    void emailHasTheRightSubjectTextAndLink() throws Exception {
        overdue(45);
        escalated(45, employee);

        service.escalateOverdueTickets();

        verify(emailService).sendText("employee@example.com", "Ticket #45 is overdue and has been escalated", """
                Ticket #45 is overdue and has been escalated.

                Subject: Printer
                Priority: high
                Customer: Acme
                Deadline: 2026-01-15 09:00

                Open the ticket here:
                http://localhost:8080/employee/ticket/show-ticket/45
                """);
    }

    private void overdue(Integer... ids) {
        when(slaRepository.findOverdueTicketIds(NOW)).thenReturn(List.of(ids));
    }

    private void escalated(int id, User assignedTo) {
        Customer customer = new Customer();
        customer.setName("Acme");
        Ticket ticket = new Ticket("Printer", "Broken", "escalated", "high", null, assignedTo, customer, NOW.minusDays(3));
        ticket.setTicketId(id);
        when(escalationService.escalateIfOverdue(id)).thenReturn(new EscalatedTicket(ticket, NOW.minusHours(1)));
    }

    /** Runs the check for one ticket of this employee and returns every address that got an email. */
    private List<String> receiversFor(User assignedTo) throws Exception {
        overdue(1);
        escalated(1, assignedTo);
        service.escalateOverdueTickets();
        ArgumentCaptor<String> to = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendText(to.capture(), anyString(), anyString());
        return to.getAllValues();
    }

    private static User user(String email, String status, String role) {
        User user = new User();
        user.setEmail(email);
        user.setStatus(status);
        user.setRoles(List.of(new Role(role)));
        return user;
    }
}
