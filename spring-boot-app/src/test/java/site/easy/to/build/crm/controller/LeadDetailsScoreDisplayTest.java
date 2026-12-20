package site.easy.to.build.crm.controller;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import site.easy.to.build.crm.config.CrmUserDetails;
import site.easy.to.build.crm.config.CustomerUserDetails;
import site.easy.to.build.crm.config.SecurityConfig;
import site.easy.to.build.crm.config.oauth2.CustomOAuth2UserService;
import site.easy.to.build.crm.config.oauth2.OAuthLoginSuccessHandler;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.PipelineStage;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(LeadController.class)
@Import(SecurityConfig.class)
class LeadDetailsScoreDisplayTest {
    @Autowired private MockMvc mockMvc;

    @MockBean private LeadService leadService;
    @MockBean private AuthenticationUtils authenticationUtils;
    @MockBean private UserService userService;
    @MockBean private CustomerService customerService;
    @MockBean private LeadActionService leadActionService;
    @MockBean private GoogleCalendarApiService googleCalendarApiService;
    @MockBean private FileService fileService;
    @MockBean private GoogleDriveApiService googleDriveApiService;
    @MockBean private GoogleDriveFileService googleDriveFileService;
    @MockBean private FileUtil fileUtil;
    @MockBean private LeadEmailSettingsService leadEmailSettingsService;
    @MockBean private GoogleGmailApiService googleGmailApiService;
    @MockBean private EntityManager entityManager;
    @MockBean private PipelineService pipelineService;
    @MockBean private ContractService contractService;
    @MockBean private OAuthLoginSuccessHandler oauthLoginSuccessHandler;
    @MockBean private CustomOAuth2UserService customOAuth2UserService;
    @MockBean private CrmUserDetails crmUserDetails;
    @MockBean private CustomerUserDetails customerUserDetails;

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void leadDetailsDisplayScoreAndUnassignedEmployeeUsingTheExistingBadgeStyle() throws Exception {
        User manager = new User();
        manager.setId(12);
        manager.setStatus("active");
        Customer customer = new Customer();
        customer.setName("Test customer");
        Lead lead = new Lead();
        lead.setLeadId(15);
        lead.setName("Scored lead");
        lead.setStatus("scheduled");
        lead.setPipelineStage(PipelineStage.NEW);
        lead.setLeadScore(78);
        lead.setCustomer(customer);
        lead.setEmployee(null);

        when(authenticationUtils.getLoggedInUserId(org.mockito.ArgumentMatchers.any())).thenReturn(12);
        when(userService.findById(12)).thenReturn(manager);
        when(leadService.findByLeadId(15)).thenReturn(lead);
        when(fileService.findByLeadId(15)).thenReturn(List.of());
        when(pipelineService.getStageHistory(15, 12, true)).thenReturn(List.of());

        mockMvc.perform(get("/employee/lead/show/15"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("badge badge-info")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Lead Priority Score:")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("78")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Unassigned")));
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void leadDetailsDisplayLostReasonAndOutcomeControls() throws Exception {
        User manager = new User();
        manager.setId(12);
        manager.setStatus("active");
        Customer customer = new Customer();
        customer.setName("Test customer");
        Lead lead = new Lead();
        lead.setLeadId(15);
        lead.setName("Lost prospect");
        lead.setStatus("scheduled");
        lead.setPipelineStage(PipelineStage.LOST);
        lead.setLostReason("Budget not approved");
        lead.setCustomer(customer);

        when(authenticationUtils.getLoggedInUserId(org.mockito.ArgumentMatchers.any())).thenReturn(12);
        when(userService.findById(12)).thenReturn(manager);
        when(leadService.findByLeadId(15)).thenReturn(lead);
        when(fileService.findByLeadId(15)).thenReturn(List.of());
        when(pipelineService.getStageHistory(15, 12, true)).thenReturn(List.of());
        when(contractService.findByLeadId(15)).thenReturn(null);

        mockMvc.perform(get("/employee/lead/show/15"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Lost reason:")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Budget not approved")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Mark as Won")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Mark as Lost")));
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void markAsLostFormPostsLostReasonWithCsrfToTheLeadOutcomeEndpoint() throws Exception {
        User manager = new User();
        manager.setId(12);
        manager.setStatus("active");
        Customer customer = new Customer();
        customer.setName("Test customer");
        Lead lead = new Lead();
        lead.setLeadId(57);
        lead.setName("Pipeline Test Lead");
        lead.setStatus("assign-to-sales");
        lead.setPipelineStage(PipelineStage.WON);
        lead.setCustomer(customer);

        when(authenticationUtils.getLoggedInUserId(org.mockito.ArgumentMatchers.any())).thenReturn(12);
        when(userService.findById(12)).thenReturn(manager);
        when(leadService.findByLeadId(57)).thenReturn(lead);
        when(fileService.findByLeadId(57)).thenReturn(List.of());
        when(pipelineService.getStageHistory(57, 12, true)).thenReturn(List.of());
        when(contractService.findByLeadId(57)).thenReturn(null);

        String html = mockMvc.perform(get("/employee/lead/show/57")
                        .flashAttr("errorMessage", "A lost reason is required"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertTrue(html.contains("alert alert-danger"));
        assertTrue(html.contains("A lost reason is required"));
        Matcher forms = Pattern.compile("<form\\b[^>]*action=\"/employee/pipeline/outcome/57\"[^>]*>(.*?)</form>",
                Pattern.DOTALL).matcher(html);
        String lostForm = null;
        int outcomeForms = 0;
        while (forms.find()) {
            outcomeForms++;
            String body = forms.group(1);
            if (body.contains("value=\"LOST\"")) {
                lostForm = forms.group();
            }
        }

        assertEquals(2, outcomeForms, "Won and lost controls must be independent forms");
        assertTrue(lostForm != null, "The LOST outcome form should render");
        assertTrue(lostForm.contains("method=\"post\""));
        assertTrue(lostForm.contains("name=\"csrf\""), "A CSRF parameter must be submitted");
        assertTrue(lostForm.contains("name=\"outcome\" value=\"LOST\""));
        assertTrue(lostForm.contains("name=\"lostReason\""));
        assertTrue(lostForm.contains("type=\"submit\" class=\"btn btn-secondary btn-sm\">Mark as Lost"));
        assertFalse(lostForm.substring(lostForm.indexOf(">") + 1).contains("<form"),
                "Outcome forms must not be nested");
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void wonLeadDetailsShowExistingContractAction() throws Exception {
        User manager = new User();
        manager.setId(12);
        manager.setStatus("active");
        Lead lead = new Lead();
        lead.setLeadId(15);
        lead.setName("Won prospect");
        lead.setStatus("scheduled");
        lead.setPipelineStage(PipelineStage.WON);
        Customer customer = new Customer();
        customer.setName("Test customer");
        lead.setCustomer(customer);
        Contract contract = new Contract();
        contract.setContractId(99);

        when(authenticationUtils.getLoggedInUserId(org.mockito.ArgumentMatchers.any())).thenReturn(12);
        when(userService.findById(12)).thenReturn(manager);
        when(leadService.findByLeadId(15)).thenReturn(lead);
        when(fileService.findByLeadId(15)).thenReturn(List.of());
        when(pipelineService.getStageHistory(15, 12, true)).thenReturn(List.of());
        when(contractService.findByLeadId(15)).thenReturn(contract);

        mockMvc.perform(get("/employee/lead/show/15"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("View Contract")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/employee/contract/show-details/99")));
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void legacyContractLinkedLeadShowsBothLabelsViewLinkAndNoOutcomeControls() throws Exception {
        User manager = new User();
        manager.setId(12);
        manager.setStatus("active");
        Lead lead = new Lead();
        lead.setLeadId(16);
        lead.setName("Legacy prospect");
        lead.setStatus("scheduled");
        lead.setPipelineStage(PipelineStage.NEW);
        Customer customer = new Customer();
        customer.setName("Test customer");
        lead.setCustomer(customer);
        Contract contract = new Contract();
        contract.setContractId(98);

        when(authenticationUtils.getLoggedInUserId(org.mockito.ArgumentMatchers.any())).thenReturn(12);
        when(userService.findById(12)).thenReturn(manager);
        when(leadService.findByLeadId(16)).thenReturn(lead);
        when(fileService.findByLeadId(16)).thenReturn(List.of());
        when(pipelineService.getStageHistory(16, 12, true)).thenReturn(List.of());
        when(contractService.findByLeadId(16)).thenReturn(contract);

        mockMvc.perform(get("/employee/lead/show/16"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Contract linked")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Legacy stage — pending data-owner review")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/employee/contract/show-details/98")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Mark as Lost"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Mark as Won"))));
    }
}
