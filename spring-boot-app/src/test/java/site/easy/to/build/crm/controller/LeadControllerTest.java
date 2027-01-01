package site.easy.to.build.crm.controller;

import jakarta.persistence.EntityManager;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.Metamodel;
import jakarta.persistence.metamodel.SingularAttribute;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.BeanUtils;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import site.easy.to.build.crm.entity.*;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.file.FileService;
import site.easy.to.build.crm.service.lead.LeadActionService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;
import site.easy.to.build.crm.util.FileUtil;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Unit tests for the Module 2 changes in LeadController (no database needed). */
class LeadControllerTest {

    private static final LocalDateTime SCORED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

    private LeadService leadService;
    private LeadActionService leadActionService;
    private ContractService contractService;
    private AuthenticationUtils authenticationUtils;
    private UserService userService;
    private MockMvc mvc;

    private User manager;
    private User employee;
    private Customer customer;
    private Lead storedLead;

    @BeforeEach
    void setUp() {
        leadService = mock(LeadService.class);
        leadActionService = mock(LeadActionService.class);
        contractService = mock(ContractService.class);
        authenticationUtils = mock(AuthenticationUtils.class);
        userService = mock(UserService.class);
        CustomerService customerService = mock(CustomerService.class);
        EntityManager entityManager = mock(EntityManager.class);

        manager = user(1, "manager1");
        employee = user(2, "employee1");
        customer = new Customer();
        customer.setCustomerId(5);
        customer.setName("Ali");
        customer.setUser(manager);
        when(customerService.findByCustomerId(5)).thenReturn(customer);

        storedLead = new Lead();
        storedLead.setLeadId(10);
        storedLead.setName("Website project");
        storedLead.setStatus("assign-to-sales");
        storedLead.setPhone("0123456789");
        storedLead.setMeetingId("meeting-1");
        storedLead.setManager(manager);
        storedLead.setEmployee(employee);
        storedLead.setCustomer(customer);
        storedLead.setFiles(new ArrayList<>());
        storedLead.setPipelineStage(PipelineStage.PROPOSAL);
        storedLead.setLeadScore(65);
        storedLead.setScoreUpdatedAt(SCORED_AT);
        storedLead.setLostReason("Old reason");
        when(leadService.findByLeadId(10)).thenReturn(storedLead);

        // JPA's save copies the form's lead onto the stored object and returns that same object.
        when(leadService.save(any())).thenAnswer(call -> {
            Lead saved = call.getArgument(0);
            if (saved.getLeadId() != 10) {
                return saved;
            }
            BeanUtils.copyProperties(saved, storedLead);
            return storedLead;
        });

        EntityType<Lead> leadType = leadColumns("name", "phone", "status", "meetingId", "pipelineStage", "leadScore",
                "scoreUpdatedAt", "lostReason", "estimatedValue", "expectedCloseDate");
        Metamodel metamodel = mock(Metamodel.class);
        when(entityManager.getMetamodel()).thenReturn(metamodel);
        when(metamodel.entity(Lead.class)).thenReturn(leadType);

        LeadController controller = new LeadController(leadService, authenticationUtils, userService, customerService,
                leadActionService, null, mock(FileService.class), null, null, mock(FileUtil.class), null, null, entityManager, contractService);
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    // ---- details page (UC-6.1) ----

    @Test
    void detailsPageShowsTheHistory() throws Exception {
        List<LeadAction> history = List.of(new LeadAction("Pipeline stage changed from NEW to QUALIFIED", SCORED_AT, storedLead));
        when(leadActionService.history(10)).thenReturn(history);

        mvc.perform(get("/employee/lead/show/10").principal(loginAs(employee, "ROLE_EMPLOYEE")))
                .andExpect(view().name("lead/show-details"))
                .andExpect(model().attribute("history", history));
    }

    // ---- contract of a lead (UC-8) ----

    @Test
    void detailsPageOpensWithTheContractOfSomebodyElse() throws Exception {
        Contract contract = new Contract();
        contract.setUser(manager);
        when(contractService.findByLeadId(10)).thenReturn(contract);

        mvc.perform(get("/employee/lead/show/10").principal(loginAs(employee, "ROLE_EMPLOYEE")))
                .andExpect(view().name("lead/show-details"))
                .andExpect(model().attribute("contract", contract));
    }

    @Test
    void deleteOfALeadWithAContractShowsTheMessage() throws Exception {
        String message = "A lead linked to a contract cannot be deleted.";
        doThrow(new IllegalArgumentException(message)).when(leadService).delete(storedLead);

        mvc.perform(post("/employee/lead/delete/10").principal(loginAs(employee, "ROLE_EMPLOYEE")))
                .andExpect(redirectedUrl("/employee/lead/show/10"))
                .andExpect(flash().attribute("errorMessage", message));
    }

    @Test
    void deleteOfALeadWithoutAContractStillWorks() throws Exception {
        mvc.perform(post("/employee/lead/delete/10").principal(loginAs(employee, "ROLE_EMPLOYEE")))
                .andExpect(redirectedUrl("/employee/lead/created-leads"));
        verify(leadService).delete(storedLead);
    }

    // ---- create ----

    @Test
    void createSavesEstimatedValueAndCloseDate() throws Exception {
        mvc.perform(createForm().param("estimatedValue", "1500.50").param("expectedCloseDate", "2027-01-31"))
                .andExpect(status().is3xxRedirection());

        Lead saved = savedLead();
        assertThat(saved.getEstimatedValue()).isEqualByComparingTo(new BigDecimal("1500.50"));
        assertThat(saved.getExpectedCloseDate()).isEqualTo(LocalDate.of(2027, 1, 31));
    }

    @Test
    void createAcceptsEmptyEstimatedValueAndCloseDate() throws Exception {
        mvc.perform(createForm().param("estimatedValue", "").param("expectedCloseDate", ""))
                .andExpect(status().is3xxRedirection());

        assertThat(savedLead().getEstimatedValue()).isNull();
        assertThat(savedLead().getExpectedCloseDate()).isNull();
    }

    @Test
    void createIgnoresStageAndScoreFromTheBrowser() throws Exception {
        mvc.perform(withForbiddenFields(createForm())).andExpect(status().is3xxRedirection());

        Lead saved = savedLead();
        assertThat(saved.getPipelineStage()).isEqualTo(PipelineStage.NEW);
        assertThat(saved.getLeadScore()).isZero();
        assertThat(saved.getScoreUpdatedAt()).isNull();
        assertThat(saved.getLostReason()).isNull();
    }

    @Test
    void createShowsTheFormAgainWhenEstimatedValueIsTooLarge() throws Exception {
        mvc.perform(createForm().param("estimatedValue", "10000000000"))
                .andExpect(view().name("lead/create-lead"))
                .andExpect(model().attributeHasFieldErrors("lead", "estimatedValue"));
        verify(leadService, never()).save(any());
    }

    // ---- update (traps 3, 4 and 5) ----

    @Test
    void updateKeepsStageScoreReasonAndMeeting() throws Exception {
        mvc.perform(withForbiddenFields(updateForm("Website project", "0123456789")))
                .andExpect(status().is3xxRedirection());

        Lead saved = savedLead();
        assertThat(saved.getPipelineStage()).isEqualTo(PipelineStage.PROPOSAL);
        assertThat(saved.getLeadScore()).isEqualTo(65);
        assertThat(saved.getScoreUpdatedAt()).isEqualTo(SCORED_AT);
        assertThat(saved.getLostReason()).isEqualTo("Old reason");
        assertThat(saved.getMeetingId()).isEqualTo("meeting-1");
    }

    @Test
    void updateCanSetEstimatedValueOnAnOldLead() throws Exception {
        mvc.perform(updateForm("Website project", "0123456789")
                        .param("estimatedValue", "2000").param("expectedCloseDate", "2027-02-01"))
                .andExpect(status().is3xxRedirection());

        assertThat(savedLead().getEstimatedValue()).isEqualByComparingTo("2000");
        verify(leadActionService, never()).save(any());
    }

    @Test
    void updateSavesOneHistoryEntryWhenTheNameChanges() throws Exception {
        mvc.perform(updateForm("Mobile app", "0123456789")).andExpect(status().is3xxRedirection());

        assertThat(savedAction()).isEqualTo("The lead's name changes from Website project To Mobile app.");
    }

    @Test
    void updateHandlesAnEmptyOldPhone() throws Exception {
        storedLead.setPhone(null);

        mvc.perform(updateForm("Website project", "0199999999")).andExpect(status().is3xxRedirection());

        assertThat(savedAction()).isEqualTo("The lead's phone changes from (none) To 0199999999.");
    }

    @Test
    void updateTreatsMissingAndBlankPhoneAsTheSame() throws Exception {
        storedLead.setPhone(null);

        mvc.perform(updateForm("Website project", "")).andExpect(status().is3xxRedirection());

        verify(leadActionService, never()).save(any());
    }

    @Test
    void updateCutsHistoryTextTo255Characters() throws Exception {
        mvc.perform(updateForm("x".repeat(255), "0123456789")).andExpect(status().is3xxRedirection());

        assertThat(savedAction()).hasSize(255);
    }

    @Test
    void updateShowsTheFormAgainToAnEmployeeWhenEstimatedValueIsNegative() throws Exception {
        mvc.perform(updateForm("Website project", "0123456789").param("estimatedValue", "-0.01"))
                .andExpect(view().name("lead/update-lead"))
                .andExpect(model().attributeHasFieldErrors("lead", "estimatedValue"))
                .andExpect(model().attribute("customers", List.of(customer)));
        verify(leadService, never()).save(any());
    }

    // ---- access (trap 6) ----

    @Test
    void employeeCannotUpdateALeadAssignedToSomeoneElse() throws Exception {
        storedLead.setEmployee(manager);

        mvc.perform(updateForm("Website project", "0123456789")).andExpect(view().name("error/access-denied"));
        verify(leadService, never()).save(any());
    }

    @Test
    void employeeIsDeniedOnAnUnassignedLead() throws Exception {
        storedLead.setEmployee(null);

        mvc.perform(get("/employee/lead/show/10").principal(loginAs(employee, "ROLE_EMPLOYEE")))
                .andExpect(view().name("error/access-denied"));
        mvc.perform(get("/employee/lead/update/10").principal(loginAs(employee, "ROLE_EMPLOYEE")))
                .andExpect(view().name("error/access-denied"));
        mvc.perform(updateForm("Website project", "0123456789")).andExpect(view().name("error/access-denied"));
        mvc.perform(post("/employee/lead/delete/10").principal(loginAs(employee, "ROLE_EMPLOYEE")))
                .andExpect(view().name("error/access-denied"));
        verify(leadService, never()).save(any());
        verify(leadService, never()).delete(any());
    }

    @Test
    void managerCanOpenAndAssignAnUnassignedLead() throws Exception {
        storedLead.setEmployee(null);

        mvc.perform(get("/employee/lead/show/10").principal(loginAs(manager, "ROLE_MANAGER")))
                .andExpect(view().name("lead/show-details"));
        mvc.perform(get("/employee/lead/update/10").principal(loginAs(manager, "ROLE_MANAGER")))
                .andExpect(view().name("lead/update-lead"));
        mvc.perform(updateForm("Website project", "0123456789").principal(loginAs(manager, "ROLE_MANAGER")))
                .andExpect(status().is3xxRedirection());

        assertThat(savedLead().getEmployee()).isSameAs(employee);
        assertThat(savedAction()).isEqualTo("The lead's employee changes from (none) To employee1.");
    }

    // ---- helpers ----

    private MockHttpServletRequestBuilder createForm() {
        return post("/employee/lead/create").principal(loginAs(employee, "ROLE_EMPLOYEE"))
                .param("name", "New lead").param("phone", "").param("status", "assign-to-sales")
                .param("customerId", "5").param("employeeId", "2").param("allFiles", "[]");
    }

    private MockHttpServletRequestBuilder updateForm(String name, String phone) {
        return post("/employee/lead/update").principal(loginAs(employee, "ROLE_EMPLOYEE"))
                .param("leadId", "10").param("name", name).param("phone", phone).param("status", "assign-to-sales")
                .param("customerId", "5").param("employeeId", "2").param("allFiles", "[]");
    }

    private MockHttpServletRequestBuilder withForbiddenFields(MockHttpServletRequestBuilder form) {
        return form.param("pipelineStage", "WON").param("leadScore", "100")
                .param("scoreUpdatedAt", "2020-01-01T00:00:00").param("lostReason", "Hacked");
    }

    private UsernamePasswordAuthenticationToken loginAs(User user, String role) {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(user.getId());
        return new UsernamePasswordAuthenticationToken(user.getUsername(), "pw", AuthorityUtils.createAuthorityList(role));
    }

    private User user(int id, String username) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        user.setStatus("active");
        when(userService.findById(id)).thenReturn(user);
        return user;
    }

    private Lead savedLead() {
        ArgumentCaptor<Lead> saved = ArgumentCaptor.forClass(Lead.class);
        verify(leadService, atLeastOnce()).save(saved.capture());
        return saved.getValue();
    }

    private String savedAction() {
        ArgumentCaptor<LeadAction> saved = ArgumentCaptor.forClass(LeadAction.class);
        verify(leadActionService, times(1)).save(saved.capture());
        return saved.getValue().getAction();
    }

    @SuppressWarnings("unchecked")
    private static EntityType<Lead> leadColumns(String... names) {
        EntityType<Lead> type = mock(EntityType.class);
        Set<SingularAttribute<? super Lead, ?>> attributes = new LinkedHashSet<>();
        for (String name : names) {
            SingularAttribute<Lead, Object> attribute = mock(SingularAttribute.class);
            when(attribute.getName()).thenReturn(name);
            attributes.add(attribute);
        }
        when(type.getSingularAttributes()).thenReturn(attributes);
        return type;
    }
}
