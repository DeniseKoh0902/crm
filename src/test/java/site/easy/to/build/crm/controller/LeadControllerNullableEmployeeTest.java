package site.easy.to.build.crm.controller;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.google.service.calendar.GoogleCalendarApiService;
import site.easy.to.build.crm.google.service.drive.GoogleDriveApiService;
import site.easy.to.build.crm.google.service.gmail.GoogleGmailApiService;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.drive.GoogleDriveFileService;
import site.easy.to.build.crm.service.file.FileService;
import site.easy.to.build.crm.service.lead.LeadActionService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.pipeline.PipelineService;
import site.easy.to.build.crm.service.settings.LeadEmailSettingsService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;
import site.easy.to.build.crm.util.FileUtil;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeadControllerNullableEmployeeTest {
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

    @Test
    void employeeIsDeniedAccessToUnassignedLeadWithoutNullPointerException() {
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                "employee", "n/a", List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
        User loggedInUser = new User();
        loggedInUser.setId(12);
        loggedInUser.setStatus("active");
        Lead unassignedLead = new Lead();
        unassignedLead.setEmployee(null);

        when(authenticationUtils.getLoggedInUserId(authentication)).thenReturn(12);
        when(userService.findById(12)).thenReturn(loggedInUser);
        when(leadService.findByLeadId(7)).thenReturn(unassignedLead);

        assertEquals("error/access-denied", leadController.showDetails(7, new org.springframework.ui.ExtendedModelMap(), authentication));
    }
}
