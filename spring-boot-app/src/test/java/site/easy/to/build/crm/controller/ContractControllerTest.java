package site.easy.to.build.crm.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import site.easy.to.build.crm.cron.ContractExpirationChecker;
import site.easy.to.build.crm.entity.*;
import site.easy.to.build.crm.service.contract.ContractApprovalService;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;
import site.easy.to.build.crm.util.FileUtil;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Unit tests for UC-8 Convert Won Lead to Contract in ContractController (no database needed). */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ContractControllerTest {

    private static final String DETAILS = "/employee/contract/show-details/";
    private static final String NOT_WON = "Only a won lead can be converted to a contract.";

    @Mock private ContractService contractService;
    @Mock private LeadService leadService;
    @Mock private FileUtil fileUtil;
    @Mock private AuthenticationUtils authenticationUtils;
    @Mock private UserService userService;
    @Mock private CustomerService customerService;
    @Mock private ContractExpirationChecker contractExpirationChecker;
    @Mock private ContractApprovalService contractApprovalService;
    @InjectMocks private ContractController controller; // the services that are not listed here are null
    private MockMvc mvc;

    private User manager;
    private User employee;
    private Customer leadCustomer;
    private Customer otherCustomer;
    private Lead lead;
    private Contract saved;

    @BeforeEach
    void setUp() {
        manager = user(1);
        employee = user(2);
        leadCustomer = customer(5, manager); // created by somebody else
        otherCustomer = customer(6, employee);
        when(customerService.findByCustomerId(5)).thenReturn(leadCustomer);
        when(customerService.findByCustomerId(6)).thenReturn(otherCustomer);

        lead = new Lead();
        lead.setLeadId(10);
        lead.setEmployee(employee);
        when(leadService.prepareContract(eq(10), anyInt(), anyBoolean())).thenAnswer(call -> {
            Contract contract = new Contract();
            contract.setSubject("Website project");
            contract.setLead(lead);
            contract.setCustomer(leadCustomer);
            return contract;
        });
        when(leadService.convertToContract(eq(10), any(), anyInt(), anyBoolean())).thenAnswer(call -> save(call.getArgument(1)));
        when(contractApprovalService.isEditable("draft")).thenReturn(true);
        when(contractApprovalService.getCloseOptions("draft")).thenReturn(List.of("canceled"));
        when(contractService.save(any())).thenAnswer(call -> save(call.getArgument(0)));

        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    // ---- opening the form ----

    @Test
    void formIsFilledInFromTheLead() throws Exception {
        Contract contract = (Contract) mvc.perform(openForm("10")).andExpect(view().name("contract/create"))
                .andReturn().getModelAndView().getModel().get("contract");

        assertThat(contract.getSubject()).isEqualTo("Website project");
        assertThat(contract.getLead()).isSameAs(lead);
        assertThat(contract.getCustomer()).isSameAs(leadCustomer);
        verify(leadService).prepareContract(10, 2, false);
    }

    @Test
    void formWithoutALeadIsEmpty() throws Exception {
        Contract contract = (Contract) mvc.perform(get("/employee/contract/create").principal(loginAs(employee)))
                .andExpect(view().name("contract/create")).andReturn().getModelAndView().getModel().get("contract");

        assertThat(contract.getSubject()).isNull();
        assertThat(contract.getLead()).isNull();
        verifyNoInteractions(leadService);
    }

    @Test
    void openingAConvertedLeadOpensItsContract() throws Exception {
        doReturn(existingContract(manager)).when(leadService).prepareContract(10, 2, false);

        mvc.perform(openForm("10")).andExpect(redirectedUrl(DETAILS + 77));
    }

    @Test
    void openingIsRefusedWithTheRightPage() throws Exception {
        doThrow(new IllegalArgumentException(NOT_WON)).when(leadService).prepareContract(10, 2, false);
        mvc.perform(openForm("10")).andExpect(redirectedUrl("/employee/lead/show/10"))
                .andExpect(flash().attribute("errorMessage", NOT_WON));

        doThrow(new AccessDeniedException("no")).when(leadService).prepareContract(10, 2, false);
        mvc.perform(openForm("10")).andExpect(view().name("error/access-denied"));

        doThrow(new NoSuchElementException("no")).when(leadService).prepareContract(10, 2, false);
        mvc.perform(openForm("10")).andExpect(view().name("error/not-found"));
    }

    // ---- saving ----

    @Test
    void savingOpensTheNewContractAndKeepsCents() throws Exception {
        mvc.perform(form("10", "4500.50").param("status", "active").param("contractId", "3"))
                .andExpect(redirectedUrl(DETAILS + 50));

        assertThat(saved.getAmount()).isEqualByComparingTo("4500.50");
        assertThat(saved.getStatus()).isEqualTo("draft");
        assertThat(saved.getUser()).isSameAs(employee);
        assertThat(saved.getCreatedAt()).isNotNull();
        verify(leadService).convertToContract(10, saved, 2, false);
        verify(leadService, never()).prepareContract(anyInt(), anyInt(), anyBoolean()); // the lock must be first
        verify(contractService, never()).save(any());
        verify(fileUtil).saveFiles(any(), eq(saved));
    }

    @Test
    void savingALeadThatSomebodyConvertedFirstOpensThatContract() throws Exception {
        doReturn(existingContract(manager)).when(leadService).convertToContract(eq(10), any(), eq(2), eq(false));

        mvc.perform(form("10", "100")).andExpect(redirectedUrl(DETAILS + 77));
        verifyNoInteractions(fileUtil); // its files must not go to the other contract
    }

    @Test
    void savingIsRefusedWithTheRightPage() throws Exception {
        doThrow(new IllegalArgumentException(NOT_WON)).when(leadService).convertToContract(eq(10), any(), eq(2), eq(false));
        mvc.perform(form("10", "100")).andExpect(redirectedUrl("/employee/lead/show/10"))
                .andExpect(flash().attribute("errorMessage", NOT_WON));

        doThrow(new AccessDeniedException("no")).when(leadService).convertToContract(eq(10), any(), eq(2), eq(false));
        mvc.perform(form("10", "100")).andExpect(view().name("error/access-denied"));

        doThrow(new NoSuchElementException("no")).when(leadService).convertToContract(eq(10), any(), eq(2), eq(false));
        mvc.perform(form("10", "100")).andExpect(view().name("error/not-found"));
    }

    @Test
    void invalidFieldsShowTheFormAgainWithTheLeadAndItsCustomer() throws Exception {
        Contract contract = (Contract) mvc.perform(form("10", "-1")).andExpect(view().name("contract/create"))
                .andExpect(model().attributeHasFieldErrors("contract", "amount"))
                .andReturn().getModelAndView().getModel().get("contract");

        assertThat(contract.getLead()).isSameAs(lead);
        assertThat(contract.getCustomer()).isSameAs(leadCustomer); // not customer 6 from the form
        assertThat(saved).isNull();
    }

    @Test
    void invalidFieldsDoNotSkipTheLeadChecks() throws Exception {
        doThrow(new AccessDeniedException("no")).when(leadService).prepareContract(10, 2, false);
        mvc.perform(form("10", "-1")).andExpect(view().name("error/access-denied"));

        doReturn(existingContract(manager)).when(leadService).prepareContract(10, 2, false);
        mvc.perform(form("10", "-1")).andExpect(redirectedUrl(DETAILS + 77));
    }

    @Test
    void aContractWithoutALeadWorksAsBefore() throws Exception {
        mvc.perform(form(null, "100")).andExpect(redirectedUrl("/employee/contract/my-contracts"));
        assertThat(saved.getCustomer()).isSameAs(otherCustomer);
        assertThat(saved.getLead()).isNull();

        mvc.perform(post("/employee/contract/create").principal(loginAs(employee)).param("customerId", "5"))
                .andExpect(view().name("error/500")); // somebody else's customer
        verifyNoInteractions(leadService);
    }

    // ---- who may view and change a contract ----

    @Test
    void ownerAndManagerCanChangeTheContract() throws Exception {
        existingContract(employee);

        for (User user : List.of(employee, manager)) {
            mvc.perform(get(DETAILS + 77).principal(loginAs(user))).andExpect(view().name("contract/show-details"))
                    .andExpect(model().attribute("canManage", true)).andExpect(model().attribute("editable", true))
                    .andExpect(model().attribute("closeOptions", List.of("canceled")));
        }
    }

    @Test
    void employeeOfTheLeadCanOnlyViewTheContract() throws Exception {
        existingContract(manager);

        mvc.perform(get(DETAILS + 77).principal(loginAs(employee))).andExpect(view().name("contract/show-details"))
                .andExpect(model().attribute("canManage", false)).andExpect(model().attribute("editable", false))
                .andExpect(model().attribute("closeOptions", List.of()));
        mvc.perform(get("/employee/contract/update/77").principal(loginAs(employee))).andExpect(view().name("error/access-denied"));
        mvc.perform(post("/employee/contract/delete/77").principal(loginAs(employee))).andExpect(view().name("error/access-denied"));
        verify(contractService, never()).delete(any());
    }

    @Test
    void otherEmployeesCannotViewTheContract() throws Exception {
        Contract contract = existingContract(manager);
        mvc.perform(get(DETAILS + 77).principal(loginAs(user(3)))).andExpect(view().name("error/access-denied"));

        lead.setEmployee(null);
        mvc.perform(get(DETAILS + 77).principal(loginAs(employee))).andExpect(view().name("error/access-denied"));

        contract.setLead(null);
        mvc.perform(get(DETAILS + 77).principal(loginAs(employee))).andExpect(view().name("error/access-denied"));
    }

    // ---- helpers ----

    private MockHttpServletRequestBuilder openForm(String leadId) {
        return get("/employee/contract/create").param("leadId", leadId).principal(loginAs(employee));
    }

    /** The form always sends customer 6, which is not the lead's customer. */
    private MockHttpServletRequestBuilder form(String leadId, String amount) {
        MockHttpServletRequestBuilder form = post("/employee/contract/create").principal(loginAs(employee))
                .param("subject", "Website").param("amount", amount).param("customerId", "6").param("allFiles", "[]")
                .param("startDate", LocalDate.now().plusDays(1).toString()).param("endDate", LocalDate.now().plusDays(30).toString());
        return leadId == null ? form : form.param("leadId", leadId);
    }

    private Contract save(Contract contract) {
        contract.setContractId(50);
        saved = contract;
        return contract;
    }

    private Contract existingContract(User owner) {
        Contract contract = new Contract();
        contract.setContractId(77);
        contract.setUser(owner);
        contract.setLead(lead);
        contract.setCustomer(leadCustomer);
        contract.setFiles(new ArrayList<>());
        when(contractService.findByContractId(77)).thenReturn(contract);
        return contract;
    }

    private UsernamePasswordAuthenticationToken loginAs(User user) {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(user.getId());
        return new UsernamePasswordAuthenticationToken("user", "pw",
                AuthorityUtils.createAuthorityList(user == manager ? "ROLE_MANAGER" : "ROLE_EMPLOYEE"));
    }

    private User user(int id) {
        User user = new User();
        user.setId(id);
        user.setStatus("active");
        when(userService.findById(id)).thenReturn(user);
        return user;
    }

    private static Customer customer(int id, User creator) {
        Customer customer = new Customer();
        customer.setCustomerId(id);
        customer.setUser(creator);
        return customer;
    }
}
