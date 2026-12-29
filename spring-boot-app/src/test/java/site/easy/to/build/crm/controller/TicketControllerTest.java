package site.easy.to.build.crm.controller;

import jakarta.persistence.EntityManager;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.Metamodel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.CustomerLoginInfo;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.TicketStatusHistory;
import site.easy.to.build.crm.entity.TicketSurvey;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.entity.settings.TicketEmailSettings;
import site.easy.to.build.crm.google.service.gmail.GoogleGmailApiService;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.email.EmailException;
import site.easy.to.build.crm.service.email.EmailService;
import site.easy.to.build.crm.service.settings.TicketEmailSettingsService;
import site.easy.to.build.crm.service.ticket.SlaService;
import site.easy.to.build.crm.service.ticket.SurveyService;
import site.easy.to.build.crm.service.ticket.TicketService;
import site.easy.to.build.crm.service.ticket.TicketStatusService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Unit tests for the ticket status parts of TicketController (no database needed). */
class TicketControllerTest {

    private static final LocalDateTime CREATED = LocalDateTime.of(2026, 1, 15, 10, 30);
    private static final int OWNER = 1;
    private static final int OTHER_EMPLOYEE = 2;
    private static final int MANAGER = 3;

    private TicketService ticketService;
    private TicketStatusService ticketStatusService;
    private SlaService slaService;
    private EmailService emailService;
    private SurveyService surveyService;
    private TicketEmailSettingsService emailSettingsService;
    private AuthenticationUtils authenticationUtils;
    private UserService userService;
    private TicketController controller;
    private RedirectAttributesModelMap redirect;

    @BeforeEach
    void setUp() {
        ticketService = mock(TicketService.class);
        ticketStatusService = mock(TicketStatusService.class);
        slaService = mock(SlaService.class);
        emailService = mock(EmailService.class);
        surveyService = mock(SurveyService.class);
        emailSettingsService = mock(TicketEmailSettingsService.class);
        authenticationUtils = mock(AuthenticationUtils.class);
        userService = mock(UserService.class);
        CustomerService customerService = mock(CustomerService.class);
        redirect = new RedirectAttributesModelMap();

        User owner = user(OWNER, "owner");
        user(OTHER_EMPLOYEE, "other");
        User manager = user(MANAGER, "manager");

        Customer customer = new Customer();
        customer.setCustomerId(7);
        customer.setUser(owner);
        customer.setName("Ana");
        customer.setEmail("ana@example.com");
        CustomerLoginInfo customerLogin = new CustomerLoginInfo();
        customerLogin.setId(70);
        customer.setCustomerLoginInfo(customerLogin);
        when(customerService.findByCustomerId(7)).thenReturn(customer);

        // Ticket #5 in the database: closed, assigned to OWNER
        Ticket stored = new Ticket("Printer", "Broken", "closed", "low", manager, owner, customer, CREATED);
        stored.setTicketId(5);
        when(ticketService.findByTicketId(5)).thenReturn(stored);
        when(ticketService.save(any())).thenAnswer(call -> call.getArgument(0));

        controller = new TicketController(ticketService, authenticationUtils, userService, customerService,
                emailSettingsService, mock(GoogleGmailApiService.class), emptyEntityManager(), ticketStatusService, slaService,
                emailService, surveyService, "http://localhost:8080/");
    }

    @Test
    void updateKeepsStatusAndCreatedAtFromDatabase() throws Exception {
        String view = update(OWNER, login(OWNER, "ROLE_EMPLOYEE"));

        ArgumentCaptor<Ticket> saved = ArgumentCaptor.forClass(Ticket.class);
        verify(ticketService).save(saved.capture());
        assertThat(view).isEqualTo("redirect:/employee/ticket/assigned-tickets");
        assertThat(saved.getValue().getSubject()).isEqualTo("New subject");
        assertThat(saved.getValue().getStatus()).isEqualTo("closed");
        assertThat(saved.getValue().getCreatedAt()).isEqualTo(CREATED);
    }

    @Test
    void employeeCannotTakeAnotherEmployeesTicket() throws Exception {
        String view = update(OTHER_EMPLOYEE, login(OTHER_EMPLOYEE, "ROLE_EMPLOYEE"));

        assertThat(view).isEqualTo("error/access-denied");
        verify(ticketService, never()).save(any());
    }

    @Test
    void managerCanStillReassignATicket() throws Exception {
        update(OTHER_EMPLOYEE, login(MANAGER, "ROLE_MANAGER"));

        ArgumentCaptor<Ticket> saved = ArgumentCaptor.forClass(Ticket.class);
        verify(ticketService).save(saved.capture());
        assertThat(saved.getValue().getEmployee().getId()).isEqualTo(OTHER_EMPLOYEE);
    }

    @Test
    void changeStatusIsDeniedForAnotherEmployeeOnGetAndPost() {
        Authentication other = login(OTHER_EMPLOYEE, "ROLE_EMPLOYEE");

        assertThat(controller.showChangeStatusForm(5, new ExtendedModelMap(), other)).isEqualTo("error/access-denied");
        assertThat(controller.changeStatus(5, "reopened", null, other, redirect)).isEqualTo("error/access-denied");
        verify(ticketStatusService, never()).changeStatus(anyInt(), any(), any(), any());
    }

    @Test
    void changeStatusOfUnknownTicketShowsNotFound() {
        Authentication manager = login(MANAGER, "ROLE_MANAGER");

        assertThat(controller.showChangeStatusForm(99, new ExtendedModelMap(), manager)).isEqualTo("error/not-found");
        assertThat(controller.changeStatus(99, "reopened", null, manager, redirect)).isEqualTo("error/not-found");
        verify(ticketStatusService, never()).changeStatus(anyInt(), any(), any(), any());
    }

    @Test
    void changeStatusSuccessGoesToTicketPage() {
        when(ticketStatusService.changeStatus(5, "reopened", "manager", "Again")).thenReturn(change());

        String view = controller.changeStatus(5, "reopened", "Again", login(MANAGER, "ROLE_MANAGER"), redirect);

        assertThat(view).isEqualTo("redirect:/employee/ticket/show-ticket/5");
        assertThat(flash("successMessage")).isEqualTo("Status updated");
    }

    @Test
    void rejectedChangeShowsTheReasonAndKeepsTheNote() {
        when(ticketStatusService.changeStatus(anyInt(), any(), any(), any()))
                .thenThrow(new IllegalArgumentException("A ticket cannot change from closed to in-progress."));

        String view = controller.changeStatus(5, "in-progress", "My note", login(OWNER, "ROLE_EMPLOYEE"), redirect);

        assertThat(view).isEqualTo("redirect:/employee/ticket/change-status/5");
        assertThat(flash("errorMessage")).isEqualTo("A ticket cannot change from closed to in-progress.");
        assertThat(flash("note")).isEqualTo("My note");
    }

    @Test
    void saveFailureShowsTryAgain() {
        when(ticketStatusService.changeStatus(anyInt(), any(), any(), any())).thenThrow(new IllegalStateException("database error"));

        controller.changeStatus(5, "reopened", null, login(OWNER, "ROLE_EMPLOYEE"), redirect);

        assertThat(flash("errorMessage")).isEqualTo("The status could not be changed. Please try again.");
    }

    @Test
    void emailFailureKeepsTheStatusAndWarns() {
        OAuth2AuthenticationToken google = mock(OAuth2AuthenticationToken.class);
        when(authenticationUtils.getLoggedInUserId(google)).thenReturn(OWNER);
        when(authenticationUtils.getOAuthUserFromAuthentication(google)).thenThrow(new IllegalStateException("Gmail error"));
        when(ticketStatusService.changeStatus(5, "reopened", "owner", null)).thenReturn(change());

        String view = controller.changeStatus(5, "reopened", null, google, redirect);

        assertThat(view).isEqualTo("redirect:/employee/ticket/show-ticket/5");
        assertThat(flash("warningMessage")).isEqualTo("Status updated, but the email to the customer could not be sent.");
    }

    // UC-12 SLA deadline

    @Test
    void statusChangeIsPassedToTheSlaService() {
        when(ticketStatusService.changeStatus(5, "reopened", "manager", null)).thenReturn(change());

        controller.changeStatus(5, "reopened", null, login(MANAGER, "ROLE_MANAGER"), redirect);

        verify(slaService).updateDeadlineAfterStatusChange(ticketService.findByTicketId(5), "reopened");
    }

    @Test
    void rejectedStatusChangeDoesNotTouchTheDeadline() {
        when(ticketStatusService.changeStatus(anyInt(), any(), any(), any())).thenThrow(new IllegalArgumentException("Not allowed"));

        controller.changeStatus(5, "in-progress", null, login(MANAGER, "ROLE_MANAGER"), redirect);

        verifyNoInteractions(slaService);
    }

    @Test
    void deadlineFailureKeepsTheStatusAndWarns() {
        when(ticketStatusService.changeStatus(5, "reopened", "manager", null)).thenReturn(change());
        doThrow(new IllegalStateException("database error")).when(slaService).updateDeadlineAfterStatusChange(any(), any());

        String view = controller.changeStatus(5, "reopened", null, login(MANAGER, "ROLE_MANAGER"), redirect);

        assertThat(view).isEqualTo("redirect:/employee/ticket/show-ticket/5");
        assertThat(flash("warningMessage")).isEqualTo("Status updated, but the SLA deadline could not be set.");
        assertThat(flash("successMessage")).isNull();
        verify(ticketStatusService, times(1)).changeStatus(anyInt(), any(), any(), any());
    }

    @Test
    void updatePassesTheOldPriorityToTheSlaService() throws Exception {
        update(OWNER, login(OWNER, "ROLE_EMPLOYEE"));

        ArgumentCaptor<Ticket> saved = ArgumentCaptor.forClass(Ticket.class);
        verify(slaService).updateDeadlineAfterPriorityChange(saved.capture(), eq("low"));
        assertThat(saved.getValue().getPriority()).isEqualTo("high");
    }

    @Test
    void createSetsTheDeadline() {
        Ticket form = new Ticket("New", "Broken", "open", "high", null, null, null, null);

        controller.createTicket(form, new BeanPropertyBindingResult(form, "ticket"), 7, Map.of(), new ExtendedModelMap(),
                OWNER, login(OWNER, "ROLE_EMPLOYEE"));

        verify(slaService).setDeadlineForNewTicket(form);
        assertThat(form.getCreatedAt()).isNotNull();
    }

    // UC-14 "ticket resolved" email

    @Test
    void resolvedTicketSendsTheRatingLink() throws Exception {
        changeTo("resolved");

        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendText(eq("ana@example.com"), subject.capture(), text.capture());
        assertThat(subject.getValue()).contains("#5", "Printer", "resolved");
        assertThat(text.getValue()).contains("#5", "Printer", "is resolved", "\nhttp://localhost:8080/customer/ticket/5\n");
        assertThat(flash("successMessage")).isEqualTo("Status updated");
    }

    @ParameterizedTest
    @ValueSource(strings = {"open", "assigned", "in-progress", "on-hold", "pending-customer-response", "escalated", "reopened", "closed", "archived"})
    void otherStatusesDoNotSendTheEmail(String status) {
        changeTo(status);

        verifyNoInteractions(emailService);
    }

    /** The settings page saves a box without a tick as null. */
    @ParameterizedTest
    @NullSource
    @ValueSource(booleans = {true, false})
    void customerSettingDecidesAboutTheEmail(Boolean statusEmails) throws Exception {
        TicketEmailSettings settings = new TicketEmailSettings();
        settings.setStatus(statusEmails);
        when(emailSettingsService.findByCustomerId(70)).thenReturn(settings);

        changeTo("resolved");

        verify(emailService, times(Boolean.TRUE.equals(statusEmails) ? 1 : 0)).sendText(any(), any(), any());
        assertThat(flash("successMessage")).isEqualTo("Status updated");
    }

    @Test
    void ratedTicketDoesNotSendTheEmail() {
        when(surveyService.getSurvey(5)).thenReturn(new TicketSurvey());

        changeTo("resolved");

        verifyNoInteractions(emailService);
        assertThat(flash("successMessage")).isEqualTo("Status updated");
    }

    @Test
    void failedResolvedEmailKeepsTheStatusAndWarns() throws Exception {
        doThrow(new EmailException("No mail server")).when(emailService).sendText(any(), any(), any());

        String view = changeTo("resolved");

        assertThat(view).isEqualTo("redirect:/employee/ticket/show-ticket/5");
        assertThat(flash("warningMessage")).isEqualTo("Status updated, but the email to the customer could not be sent.");
        assertThat(flash("successMessage")).isNull();
        verify(ticketStatusService, times(1)).changeStatus(anyInt(), any(), any(), any());
    }

    @Test
    void twoFailedEmailsShowOneWarning() throws Exception {
        OAuth2AuthenticationToken google = mock(OAuth2AuthenticationToken.class);
        when(authenticationUtils.getLoggedInUserId(google)).thenReturn(OWNER);
        when(authenticationUtils.getOAuthUserFromAuthentication(google)).thenThrow(new IllegalStateException("Gmail error"));
        doThrow(new EmailException("No mail server")).when(emailService).sendText(any(), any(), any());

        changeTo("resolved", google);

        verify(emailService).sendText(any(), any(), any());
        assertThat(flash("warningMessage")).isEqualTo("Status updated, but the email to the customer could not be sent.");
    }

    private String changeTo(String status) {
        return changeTo(status, login(OWNER, "ROLE_EMPLOYEE"));
    }

    private String changeTo(String status, Authentication authentication) {
        when(ticketStatusService.changeStatus(5, status, "owner", null))
                .thenReturn(new TicketStatusHistory(5, "in-progress", status, "owner", null, LocalDateTime.now()));
        return controller.changeStatus(5, status, null, authentication, redirect);
    }

    /** Submits an edited form: status "open" and no createdAt. */
    private String update(int newEmployeeId, Authentication authentication) throws Exception {
        Ticket form = new Ticket("New subject", "Broken", "open", "high", null, null, null, null);
        form.setTicketId(5);
        return controller.updateTicket(form, new BeanPropertyBindingResult(form, "ticket"), 7, newEmployeeId,
                authentication, new ExtendedModelMap());
    }

    private User user(int id, String username) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setStatus("active");
        when(userService.findById(id)).thenReturn(user);
        return user;
    }

    private Authentication login(int userId, String role) {
        Authentication authentication = new UsernamePasswordAuthenticationToken("user" + userId, null, AuthorityUtils.createAuthorityList(role));
        when(authenticationUtils.getLoggedInUserId(authentication)).thenReturn(userId);
        return authentication;
    }

    private TicketStatusHistory change() {
        return new TicketStatusHistory(5, "closed", "reopened", "owner", null, LocalDateTime.now());
    }

    private Object flash(String name) {
        return redirect.getFlashAttributes().get(name);
    }

    /** updateTicket reads the column names of Ticket; no columns means no change emails. */
    @SuppressWarnings("unchecked")
    private EntityManager emptyEntityManager() {
        EntityManager entityManager = mock(EntityManager.class);
        Metamodel metamodel = mock(Metamodel.class);
        EntityType<Ticket> type = mock(EntityType.class);
        when(entityManager.getMetamodel()).thenReturn(metamodel);
        when(metamodel.entity(Ticket.class)).thenReturn(type);
        when(type.getSingularAttributes()).thenReturn(Set.of());
        return entityManager;
    }
}
