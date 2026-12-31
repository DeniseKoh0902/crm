package site.easy.to.build.crm.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import site.easy.to.build.crm.config.CrmUserDetails;
import site.easy.to.build.crm.config.CustomerUserDetails;
import site.easy.to.build.crm.config.SecurityConfig;
import site.easy.to.build.crm.config.oauth2.CustomOAuth2UserService;
import site.easy.to.build.crm.config.oauth2.OAuthLoginSuccessHandler;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.CustomerLoginInfo;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.TicketSurvey;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.service.audit.AuditLogService;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.customer.CustomerLoginInfoService;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.file.FileService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.ticket.SurveyService;
import site.easy.to.build.crm.service.ticket.TicketService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Builds the real HTML of the UC-14 pages and the customer lists, so a broken expression in a template fails here (no database needed). */
@WebMvcTest({CustomerProfileController.class, SurveyController.class})
@Import(SecurityConfig.class)
class CustomerTicketPagesTest {

    private static final LocalDateTime RATED_AT = LocalDateTime.of(2026, 1, 15, 10, 30);

    @Autowired private MockMvc mvc;
    @MockBean private OAuthLoginSuccessHandler oAuthLoginSuccessHandler;
    @MockBean private CustomOAuth2UserService customOAuth2UserService;
    @MockBean private CrmUserDetails crmUserDetails;
    @MockBean private CustomerUserDetails customerUserDetails;
    @MockBean private CustomerService customerService;
    @MockBean private AuthenticationUtils authenticationUtils;
    @MockBean private CustomerLoginInfoService customerLoginInfoService;
    @MockBean private UserService userService;
    @MockBean private TicketService ticketService;
    @MockBean private ContractService contractService;
    @MockBean private LeadService leadService;
    @MockBean private FileService fileService;
    @MockBean private AuditLogService auditLogService;
    @MockBean private SurveyService surveyService;

    private Ticket ticket;
    private Lead lead;
    private Contract contract;

    @BeforeEach
    void setUp() {
        Customer customer = new Customer();
        customer.setCustomerId(7);
        customer.setName("Ana");
        CustomerLoginInfo loginInfo = new CustomerLoginInfo("ana@example.com", null, null, true, customer);
        User worker = new User();
        worker.setUsername("worker");
        worker.setEmail("worker@example.com");
        worker.setStatus("active");
        ticket = new Ticket("Printer", "Broken", "resolved", "low", null, worker, customer, RATED_AT);
        ticket.setTicketId(5);
        lead = new Lead();
        lead.setLeadId(5);
        lead.setCustomer(customer);
        lead.setEmployee(worker);
        lead.setFiles(List.of());
        contract = new Contract();
        contract.setContractId(5);
        contract.setCustomer(customer);
        contract.setUser(worker);
        contract.setFiles(List.of());

        when(customerLoginInfoService.findById(anyInt())).thenReturn(loginInfo);
        when(customerService.findByEmail("ana@example.com")).thenReturn(customer);
        when(ticketService.findCustomerTickets(7)).thenReturn(List.of(ticket));
        when(leadService.getCustomerLeads(7)).thenReturn(List.of(lead));
        when(leadService.findByLeadId(5)).thenReturn(lead);
        when(contractService.getContractsVisibleToCustomer(7)).thenReturn(List.of(contract));
        when(contractService.isVisibleToCustomer(contract)).thenReturn(true);
        when(contractService.findByContractId(5)).thenReturn(contract);
        when(ticketService.findByTicketId(5)).thenReturn(ticket);
        when(surveyService.isReadyToRate(any())).thenReturn(true);
        when(userService.findById(anyInt())).thenReturn(worker);
    }

    @Test
    void myTicketsLinksToTheTicket() throws Exception {
        assertThat(customerPage("/customer/my-tickets"))
                .contains("href=\"/customer/ticket/5\"", "worker@example.com").endsWith("</html>");
    }

    @Test
    void leadAndContractListsLinkToTheDetailPages() throws Exception {
        assertThat(customerPage("/customer/my-leads"))
                .contains("href=\"/customer/lead/5\"", "worker@example.com").endsWith("</html>");
        assertThat(customerPage("/customer/my-contracts"))
                .contains("href=\"/customer/contract/5\"", "worker@example.com").endsWith("</html>");
    }

    @Test
    void leadAndContractListsWithoutAnEmployeeDoNotCrash() throws Exception {
        lead.setEmployee(null);
        contract.setUser(null);

        assertThat(customerPage("/customer/my-leads")).contains("href=\"/customer/lead/5\"").endsWith("</html>");
        assertThat(customerPage("/customer/my-contracts")).contains("href=\"/customer/contract/5\"").endsWith("</html>");
    }

    @Test
    void ownerSeesLeadAndContractDetails() throws Exception {
        assertThat(customerPage("/customer/lead/5")).contains("worker", "</html>");
        assertThat(customerPage("/customer/contract/5")).contains("worker", "</html>");
    }

    @Test
    void ticketWithoutAnEmployeeDoesNotCrash() throws Exception {
        ticket.setEmployee(null);

        assertThat(customerPage("/customer/my-tickets")).contains("href=\"/customer/ticket/5\"").endsWith("</html>");
        assertThat(customerPage("/customer/ticket/5")).contains("Not assigned").contains("</html>");
    }

    @Test
    void resolvedTicketShowsTheForm() throws Exception {
        String html = customerPage("/customer/ticket/5");

        assertThat(html).contains("action=\"/customer/ticket/5/rate\"", "name=\"csrf\"", "maxlength=\"500\"",
                "<label class=\"form-check-label\" for=\"rating1\">1 star</label>",
                "<label class=\"form-check-label\" for=\"rating4\">4 stars</label>");
        assertThat(html.split("type=\"radio\"", -1)).hasSize(6);
        assertThat(html).doesNotContain("checked=\"checked\"");
    }

    @Test
    void errorKeepsTheStarsAndTheComment() throws Exception {
        String html = page(get("/customer/ticket/5").with(user("ana@example.com").roles("CUSTOMER"))
                .flashAttr("errorMessage", "Wrong").flashAttr("rating", "4").flashAttr("comment", "Typed <b>text</b>"));

        assertThat(html).contains("Wrong", "id=\"rating4\" value=\"4\" checked=\"checked\"", "Typed &lt;b&gt;text&lt;/b&gt;</textarea>");
        assertThat(html.split("checked=\"checked\"", -1)).hasSize(2);
    }

    @Test
    void ratedTicketShowsTheRatingWithoutAFormEvenIfReopened() throws Exception {
        when(surveyService.isReadyToRate(any())).thenReturn(false);
        when(surveyService.getSurvey(5)).thenReturn(new TicketSurvey(ticket, 4, "<script>alert(1)</script>", RATED_AT));

        assertThat(customerPage("/customer/ticket/5"))
                .contains("4 stars", "2026-01-15 10:30", "&lt;script&gt;alert(1)&lt;/script&gt;")
                .doesNotContain("<script>alert(1)", "/rate\"", SurveyService.NOT_RESOLVED_MESSAGE);
    }

    @Test
    void openTicketShowsWhenItCanBeRated() throws Exception {
        when(surveyService.isReadyToRate(any())).thenReturn(false);

        assertThat(customerPage("/customer/ticket/5")).contains(SurveyService.NOT_RESOLVED_MESSAGE).doesNotContain("/rate\"");
    }

    @Test
    void anotherCustomersTicketShowsAccessDenied() throws Exception {
        assertThat(customerPage("/customer/ticket/6")).contains("YOU DON'T HAVE PERMISSION").doesNotContain("Printer");
    }

    @Test
    void resultsPageShowsTheRatings() throws Exception {
        ticket.setEmployee(null);
        List<TicketSurvey> surveys = List.of(new TicketSurvey(ticket, 4, "<b>Good</b>", RATED_AT));
        when(surveyService.getAllSurveys()).thenReturn(surveys);
        when(surveyService.getAverageText(surveys)).thenReturn("4.0");

        assertThat(managerPage()).contains("<strong>4.0</strong>", "href=\"/employee/ticket/show-ticket/5\">#5</a>", "Printer", "Ana",
                        "Not assigned", "&lt;b&gt;Good&lt;/b&gt;", "2026-01-15 10:30",
                        "href=\"/employee/ticket/manager/survey-results\">Survey results</a>")
                .doesNotContain("No ratings yet.");
    }

    @Test
    void resultsPageWithoutRatings() throws Exception {
        assertThat(managerPage()).contains("No ratings yet.").doesNotContain("Average rating");
    }

    private String customerPage(String url) throws Exception {
        return page(get(url).with(user("ana@example.com").roles("CUSTOMER")));
    }

    private String managerPage() throws Exception {
        return page(get("/employee/ticket/manager/survey-results").with(user("boss").roles("MANAGER")));
    }

    private String page(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
}
