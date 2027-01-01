package site.easy.to.build.crm.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.TicketSurvey;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.ticket.SurveyService;
import site.easy.to.build.crm.service.ticket.TicketService;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Unit tests for UC-14 and the owner checks in CustomerProfileController (no database needed). */
class CustomerProfileControllerTest {

    private final Authentication login = new UsernamePasswordAuthenticationToken("ana@example.com", null);
    private final Customer customer = customer(7);
    private SurveyService surveyService;
    private TicketService ticketService;
    private LeadService leadService;
    private ContractService contractService;
    private CustomerProfileController controller;
    private RedirectAttributesModelMap redirect;

    @BeforeEach
    void setUp() {
        surveyService = mock(SurveyService.class);
        ticketService = mock(TicketService.class);
        leadService = mock(LeadService.class);
        contractService = mock(ContractService.class);
        when(contractService.isVisibleToCustomer(any())).thenReturn(true);
        CustomerService customerService = mock(CustomerService.class);
        redirect = new RedirectAttributesModelMap();
        when(customerService.findByEmail("ana@example.com")).thenReturn(customer);
        controller = new CustomerProfileController(customerService, null, null, null, ticketService,
                contractService, leadService, null, null, surveyService);
    }

    @Test
    void ownTicketIsShownWithItsRating() {
        Ticket ticket = ticket(customer);
        TicketSurvey survey = new TicketSurvey(ticket, 4, null, LocalDateTime.now());
        when(ticketService.findByTicketId(5)).thenReturn(ticket);
        when(surveyService.getSurvey(5)).thenReturn(survey);
        ExtendedModelMap model = new ExtendedModelMap();

        assertThat(controller.showTicketDetails(5, model, login)).isEqualTo("customer-info/ticket-detail");
        assertThat(model.get("ticket")).isSameAs(ticket);
        assertThat(model.get("survey")).isSameAs(survey);
    }

    @Test
    void anotherCustomersTicketIsDeniedOnGetAndPost() {
        Ticket other = ticket(customer(8));
        when(ticketService.findByTicketId(6)).thenReturn(other);
        doThrow(new AccessDeniedException("no")).when(surveyService).submit(6, 7, "4", "Hi");
        ExtendedModelMap model = new ExtendedModelMap();

        assertThat(controller.showTicketDetails(6, model, login)).isEqualTo("error/access-denied");
        assertThat(model).isEmpty();
        assertThat(controller.rateTicket(6, "4", "Hi", login, redirect)).isEqualTo("error/access-denied");
        assertThat(redirect.getFlashAttributes()).isEmpty();
    }

    @Test
    void unknownTicketIsDenied() {
        assertThat(controller.showTicketDetails(99, new ExtendedModelMap(), login)).isEqualTo("error/access-denied");
    }

    @Test
    void ownerCanOpenLeadAndContract() {
        Lead lead = lead(customer);
        Contract contract = contract(customer);
        when(leadService.findByLeadId(5)).thenReturn(lead);
        when(contractService.findByContractId(5)).thenReturn(contract);
        ExtendedModelMap model = new ExtendedModelMap();

        assertThat(controller.showLeadDetails(5, model, login)).isEqualTo("customer-info/lead-detail");
        assertThat(controller.showContractDetails(5, model, login)).isEqualTo("customer-info/contract-detail");
        assertThat(model.get("lead")).isSameAs(lead);
        assertThat(model.get("contract")).isSameAs(contract);
    }

    @Test
    void ownerCannotOpenAContractThatIsNotApproved() {
        Contract contract = contract(customer);
        when(contractService.findByContractId(5)).thenReturn(contract);
        when(contractService.isVisibleToCustomer(contract)).thenReturn(false);

        assertThat(controller.showContractDetails(5, new ExtendedModelMap(), login)).isEqualTo("error/access-denied");
    }

    @Test
    void anotherCustomersLeadAndContractAreDenied() {
        Lead lead = lead(customer(8));
        Contract contract = contract(customer(8));
        when(leadService.findByLeadId(6)).thenReturn(lead);
        when(contractService.findByContractId(6)).thenReturn(contract);
        ExtendedModelMap model = new ExtendedModelMap();

        assertThat(controller.showLeadDetails(6, model, login)).isEqualTo("error/access-denied");
        assertThat(controller.showContractDetails(6, model, login)).isEqualTo("error/access-denied");
        assertThat(model).isEmpty();
    }

    @Test
    void unknownLeadAndContractStillShowNotFound() {
        assertThat(controller.showLeadDetails(99, new ExtendedModelMap(), login)).isEqualTo("error/not-found");
        assertThat(controller.showContractDetails(99, new ExtendedModelMap(), login)).isEqualTo("error/not-found");
    }

    @Test
    void loginWithoutACustomerIsDenied() {
        Ticket ticket = ticket(customer);
        when(ticketService.findByTicketId(5)).thenReturn(ticket);
        Authentication unknown = new UsernamePasswordAuthenticationToken("nobody@example.com", null);

        assertThat(controller.showTicketDetails(5, new ExtendedModelMap(), unknown)).isEqualTo("error/access-denied");
        assertThat(controller.rateTicket(5, "4", null, unknown, redirect)).isEqualTo("error/access-denied");
        verifyNoInteractions(surveyService);
    }

    @Test
    void submitThanksTheCustomer() {
        String view = controller.rateTicket(5, "4", "Good", login, redirect);

        verify(surveyService).submit(5, 7, "4", "Good");
        assertThat(view).isEqualTo("redirect:/customer/ticket/5");
        assertThat(flash("successMessage")).isEqualTo("Thank you for your feedback!");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "You have already rated this ticket.",
            "You can rate the support after your ticket is resolved.",
            "Please select a rating from 1 to 5 stars.",
            "The comment cannot be longer than 500 characters."})
    void everyErrorKeepsTheInput(String message) {
        doThrow(new IllegalArgumentException(message)).when(surveyService).submit(5, 7, "4", "Typed");

        assertErrorKeepsInput(message);
    }

    @Test
    void databaseErrorKeepsTheInput() {
        doThrow(new IllegalStateException("database error")).when(surveyService).submit(5, 7, "4", "Typed");

        assertErrorKeepsInput("Your rating could not be saved. Please try again.");
    }

    private void assertErrorKeepsInput(String message) {
        assertThat(controller.rateTicket(5, "4", "Typed", login, redirect)).isEqualTo("redirect:/customer/ticket/5");
        assertThat(flash("errorMessage")).isEqualTo(message);
        assertThat(flash("rating")).isEqualTo("4");
        assertThat(flash("comment")).isEqualTo("Typed");
        assertThat(flash("successMessage")).isNull();
    }

    private static Customer customer(int id) {
        Customer customer = new Customer();
        customer.setCustomerId(id);
        return customer;
    }

    private static Ticket ticket(Customer owner) {
        Ticket ticket = new Ticket();
        ticket.setCustomer(owner);
        return ticket;
    }

    private static Lead lead(Customer owner) {
        Lead lead = new Lead();
        lead.setCustomer(owner);
        lead.setFiles(List.of());
        return lead;
    }

    private static Contract contract(Customer owner) {
        Contract contract = new Contract();
        contract.setCustomer(owner);
        contract.setFiles(List.of());
        return contract;
    }

    private Object flash(String name) {
        return redirect.getFlashAttributes().get(name);
    }
}
