package site.easy.to.build.crm.controller;

import jakarta.persistence.EntityManager;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.Metamodel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.PipelineStage;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.google.service.calendar.GoogleCalendarApiService;
import site.easy.to.build.crm.google.service.drive.GoogleDriveApiService;
import site.easy.to.build.crm.google.service.gmail.GoogleGmailApiService;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.drive.GoogleDriveFileService;
import site.easy.to.build.crm.service.file.FileService;
import site.easy.to.build.crm.service.lead.LeadActionService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.pipeline.PipelineService;
import site.easy.to.build.crm.service.settings.LeadEmailSettingsService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;
import site.easy.to.build.crm.util.FileUtil;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression tests for the Phase 4.5 lead-management fixes in the Sales Pipeline module
 * (S2, D1, D4, D6, D7, D8 in docs/requirements/decision-register.md).
 */
@ExtendWith(MockitoExtension.class)
class LeadControllerSalesPipelineFixesTest {
    @Mock private LeadService leadService;
    @Mock private AuthenticationUtils authenticationUtils;
    @Mock private UserService userService;
    @Mock private CustomerService customerService;
    @Mock private LeadActionService leadActionService;
    @Mock private GoogleCalendarApiService googleCalendarApiService;
    @Mock private FileService fileService;
    @Mock private GoogleDriveApiService googleDriveApiService;
    @Mock private GoogleDriveFileService googleDriveFileService;
    @Mock private FileUtil fileUtil;
    @Mock private LeadEmailSettingsService leadEmailSettingsService;
    @Mock private GoogleGmailApiService googleGmailApiService;
    @Mock private EntityManager entityManager;
    @Mock private PipelineService pipelineService;
    @Mock private ContractService contractService;

    @InjectMocks
    private LeadController leadController;

    private User manager;
    private User assignedEmployee;
    private User otherEmployee;
    private Customer customer;

    @BeforeEach
    void setUp() {
        manager = user(1);
        assignedEmployee = user(12);
        otherEmployee = user(99);
        customer = new Customer();
        customer.setCustomerId(5);
        customer.setName("Customer");
        customer.setUser(manager);
    }

    // ---- S2: lead update ownership ----

    @Test
    void employeeCannotUpdateLeadAssignedToAnotherEmployeeS2() throws Exception {
        UsernamePasswordAuthenticationToken authentication = employeeAuthentication();
        Lead stored = storedLead(otherEmployee);
        when(authenticationUtils.getLoggedInUserId(authentication)).thenReturn(12);
        when(userService.findById(12)).thenReturn(assignedEmployee);
        when(leadService.findByLeadId(7)).thenReturn(stored);

        Lead form = formLead();
        String view = leadController.updateLead(form, new BeanPropertyBindingResult(form, "lead"),
                5, 12, authentication, new ExtendedModelMap(), "[]", null);

        assertEquals("error/access-denied", view);
        verify(leadService, never()).save(any());
    }

    @Test
    void employeeCannotUpdateUnassignedLeadS2() throws Exception {
        UsernamePasswordAuthenticationToken authentication = employeeAuthentication();
        Lead stored = storedLead(null);
        when(authenticationUtils.getLoggedInUserId(authentication)).thenReturn(12);
        when(userService.findById(12)).thenReturn(assignedEmployee);
        when(leadService.findByLeadId(7)).thenReturn(stored);

        Lead form = formLead();
        String view = leadController.updateLead(form, new BeanPropertyBindingResult(form, "lead"),
                5, 12, authentication, new ExtendedModelMap(), "[]", null);

        assertEquals("error/access-denied", view);
        verify(leadService, never()).save(any());
    }

    // ---- D1, D7: fields not on the edit form are preserved ----

    @Test
    void editingLeadPreservesLostReasonMeetingIdAndStageD1D7() throws Exception {
        UsernamePasswordAuthenticationToken authentication = managerAuthentication();
        Lead stored = storedLead(assignedEmployee);
        stored.setPipelineStage(PipelineStage.LOST);
        stored.setLostReason("Budget not approved");
        stored.setMeetingId("calendar-event-1");
        when(authenticationUtils.getLoggedInUserId(authentication)).thenReturn(1);
        when(userService.findById(1)).thenReturn(manager);
        when(userService.findById(12)).thenReturn(assignedEmployee);
        when(customerService.findByCustomerId(5)).thenReturn(customer);
        when(leadService.findByLeadId(7)).thenReturn(stored);
        when(fileService.findByLeadId(7)).thenReturn(List.of());
        when(googleDriveFileService.getAllDriveFileByLeadId(7)).thenReturn(List.of());
        when(leadService.save(any(Lead.class))).thenAnswer(invocation -> invocation.getArgument(0));
        stubEmptyMetamodel();

        Lead form = formLead();
        String view = leadController.updateLead(form, new BeanPropertyBindingResult(form, "lead"),
                5, 12, authentication, new ExtendedModelMap(), "[]", null);

        assertEquals("redirect:/employee/lead/assigned-leads", view);
        ArgumentCaptor<Lead> saved = ArgumentCaptor.forClass(Lead.class);
        verify(leadService).save(saved.capture());
        assertEquals("Budget not approved", saved.getValue().getLostReason());
        assertEquals("calendar-event-1", saved.getValue().getMeetingId());
        assertEquals(PipelineStage.LOST, saved.getValue().getPipelineStage());
        assertEquals("Updated name", saved.getValue().getName());
    }

    // ---- D8: validation errors on the employee path no longer throw ----

    @Test
    void employeeValidationErrorReturnsFormInsteadOfNullPointerExceptionD8() throws Exception {
        UsernamePasswordAuthenticationToken authentication = employeeAuthentication();
        Lead stored = storedLead(assignedEmployee);
        stored.setFiles(List.of());
        when(authenticationUtils.getLoggedInUserId(authentication)).thenReturn(12);
        when(userService.findById(12)).thenReturn(assignedEmployee);
        when(customerService.findByCustomerId(5)).thenReturn(customer);
        when(leadService.findByLeadId(7)).thenReturn(stored);

        Lead form = formLead();
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(form, "lead");
        bindingResult.rejectValue("name", "NotBlank", "Name is required");
        String view = leadController.updateLead(form, bindingResult,
                5, 12, authentication, new ExtendedModelMap(), "[]", null);

        assertEquals("lead/update-lead", view);
        verify(leadService, never()).save(any());
    }

    // ---- D6: unassigned leads do not cause NullPointerExceptions ----

    @Test
    void employeeOpeningEditFormOfUnassignedLeadIsDeniedD6() {
        UsernamePasswordAuthenticationToken authentication = employeeAuthentication();
        when(authenticationUtils.getLoggedInUserId(authentication)).thenReturn(12);
        when(userService.findById(12)).thenReturn(assignedEmployee);
        when(leadService.findByLeadId(7)).thenReturn(storedLead(null));

        assertEquals("error/access-denied",
                leadController.showUpdatingForm(new ExtendedModelMap(), 7, authentication));
    }

    @Test
    void deletingUnassignedLeadIsDeniedWithoutExceptionD6() {
        UsernamePasswordAuthenticationToken authentication = employeeAuthentication();
        when(authenticationUtils.getLoggedInUserId(authentication)).thenReturn(12);
        when(userService.findById(12)).thenReturn(assignedEmployee);
        when(leadService.findByLeadId(7)).thenReturn(storedLead(null));

        assertEquals("error/access-denied",
                leadController.deleteLead(7, authentication, new RedirectAttributesModelMap()));
        verify(leadService, never()).delete(any());
    }

    @Test
    void deletingMissingLeadReturnsNotFoundD6() {
        when(leadService.findByLeadId(7)).thenReturn(null);

        assertEquals("error/not-found",
                leadController.deleteLead(7, employeeAuthentication(), new RedirectAttributesModelMap()));
        verify(leadService, never()).delete(any());
    }

    // ---- D4: a contract-linked lead cannot be deleted ----

    @Test
    void deletingContractLinkedLeadIsRefusedWithMessageD4() {
        UsernamePasswordAuthenticationToken authentication = employeeAuthentication();
        when(authenticationUtils.getLoggedInUserId(authentication)).thenReturn(12);
        when(userService.findById(12)).thenReturn(assignedEmployee);
        when(leadService.findByLeadId(7)).thenReturn(storedLead(assignedEmployee));
        when(contractService.hasContractForLead(7)).thenReturn(true);
        RedirectAttributesModelMap redirectAttributes = new RedirectAttributesModelMap();

        String view = leadController.deleteLead(7, authentication, redirectAttributes);

        assertEquals("redirect:/employee/lead/show/7", view);
        assertEquals("A lead linked to a contract cannot be deleted.",
                redirectAttributes.getFlashAttributes().get("errorMessage"));
        verify(leadService, never()).delete(any());
    }

    @Test
    void assignedEmployeeCanStillDeleteLeadWithoutContract() {
        UsernamePasswordAuthenticationToken authentication = employeeAuthentication();
        Lead stored = storedLead(assignedEmployee);
        when(authenticationUtils.getLoggedInUserId(authentication)).thenReturn(12);
        when(userService.findById(12)).thenReturn(assignedEmployee);
        when(leadService.findByLeadId(7)).thenReturn(stored);
        when(contractService.hasContractForLead(7)).thenReturn(false);

        assertEquals("redirect:/employee/lead/created-leads",
                leadController.deleteLead(7, authentication, new RedirectAttributesModelMap()));
        verify(leadService).delete(stored);
    }

    // ---- helpers ----

    private User user(int id) {
        User user = new User();
        user.setId(id);
        user.setUsername("user" + id);
        user.setStatus("active");
        return user;
    }

    private Lead storedLead(User employee) {
        Lead lead = new Lead();
        lead.setLeadId(7);
        lead.setName("Stored name");
        lead.setPhone("0123456789");
        lead.setStatus("scheduled");
        lead.setPipelineStage(PipelineStage.NEW);
        lead.setEmployee(employee);
        lead.setManager(manager);
        lead.setCustomer(customer);
        lead.setCreatedAt(LocalDateTime.of(2026, 1, 1, 9, 0));
        return lead;
    }

    private Lead formLead() {
        Lead lead = new Lead();
        lead.setLeadId(7);
        lead.setName("Updated name");
        lead.setPhone("0123456789");
        lead.setStatus("scheduled");
        lead.setGoogleDrive(false);
        return lead;
    }

    @SuppressWarnings("unchecked")
    private void stubEmptyMetamodel() {
        Metamodel metamodel = mock(Metamodel.class);
        EntityType<Lead> entityType = mock(EntityType.class);
        when(entityManager.getMetamodel()).thenReturn(metamodel);
        doReturn(entityType).when(metamodel).entity(Lead.class);
        doReturn(Set.of()).when(entityType).getSingularAttributes();
    }

    private UsernamePasswordAuthenticationToken employeeAuthentication() {
        return new UsernamePasswordAuthenticationToken("employee", "n/a",
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
    }

    private UsernamePasswordAuthenticationToken managerAuthentication() {
        return new UsernamePasswordAuthenticationToken("manager", "n/a",
                List.of(new SimpleGrantedAuthority("ROLE_MANAGER")));
    }
}
