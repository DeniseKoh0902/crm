package site.easy.to.build.crm.controller;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import site.easy.to.build.crm.config.CrmUserDetails;
import site.easy.to.build.crm.config.CustomerUserDetails;
import site.easy.to.build.crm.config.SecurityConfig;
import site.easy.to.build.crm.config.oauth2.CustomOAuth2UserService;
import site.easy.to.build.crm.config.oauth2.OAuthLoginSuccessHandler;
import site.easy.to.build.crm.cron.ContractExpirationChecker;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.PipelineStage;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.google.service.drive.GoogleDriveApiService;
import site.easy.to.build.crm.google.service.gmail.GoogleGmailApiService;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.drive.GoogleDriveFileService;
import site.easy.to.build.crm.service.file.FileService;
import site.easy.to.build.crm.service.settings.ContractEmailSettingsService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;
import site.easy.to.build.crm.util.FileUtil;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ContractController.class)
@Import(SecurityConfig.class)
class ContractControllerConversionTest {
    @Autowired private MockMvc mockMvc;

    @MockBean private ContractService contractService;
    @MockBean private AuthenticationUtils authenticationUtils;
    @MockBean private UserService userService;
    @MockBean private CustomerService customerService;
    @MockBean private GoogleDriveApiService googleDriveApiService;
    @MockBean private FileUtil fileUtil;
    @MockBean private FileService fileService;
    @MockBean private GoogleDriveFileService googleDriveFileService;
    @MockBean private ContractExpirationChecker contractExpirationChecker;
    @MockBean private EntityManager entityManager;
    @MockBean private ContractEmailSettingsService contractEmailSettingsService;
    @MockBean private GoogleGmailApiService googleGmailApiService;
    @MockBean private OAuthLoginSuccessHandler oauthLoginSuccessHandler;
    @MockBean private CustomOAuth2UserService customOAuth2UserService;
    @MockBean private CrmUserDetails crmUserDetails;
    @MockBean private CustomerUserDetails customerUserDetails;

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void wonLeadConversionFormPrefillsSubjectAndDisplaysLeadCustomer() throws Exception {
        User manager = activeUser(1);
        Customer customer = new Customer();
        customer.setCustomerId(43);
        customer.setName("Pipeline Customer");
        Lead lead = wonLead(customer);
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(1);
        when(userService.findById(1)).thenReturn(manager);
        when(contractService.findWonLeadForConversion(7, 1, true)).thenReturn(lead);
        when(contractService.findByLeadId(7)).thenReturn(null);
        when(customerService.findAll()).thenReturn(List.of(customer));

        mockMvc.perform(get("/employee/contract/create").param("leadId", "7"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"7\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("value=\"Won prospect\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Pipeline Customer")));
    }

    @Test
    @WithMockUser(username = "employee", roles = "EMPLOYEE")
    void getConversionFormRejectsLeadOutsideEmployeeAssignment() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(12);
        when(userService.findById(12)).thenReturn(activeUser(12));
        when(contractService.findWonLeadForConversion(7, 12, false))
                .thenThrow(new AccessDeniedException("not assigned"));

        mockMvc.perform(get("/employee/contract/create").param("leadId", "7"))
                .andExpect(status().isOk());

        verify(contractService, never()).findByLeadId(7);
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void getConversionFormRedirectsToExistingContract() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(1);
        when(userService.findById(1)).thenReturn(activeUser(1));
        when(contractService.findWonLeadForConversion(7, 1, true)).thenReturn(wonLead(new Customer()));
        Contract existing = new Contract();
        existing.setContractId(99);
        when(contractService.findByLeadId(7)).thenReturn(existing);

        mockMvc.perform(get("/employee/contract/create").param("leadId", "7"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/employee/contract/show-details/99"));
    }

    @Test
    @WithMockUser(username = "employee", roles = "EMPLOYEE")
    void postConversionRechecksAuthorizationBeforeCreatingContract() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(12);
        when(userService.findById(12)).thenReturn(activeUser(12));
        when(contractService.findWonLeadForConversion(7, 12, false))
                .thenThrow(new AccessDeniedException("not assigned"));

        mockMvc.perform(post("/employee/contract/create")
                        .with(csrf().asHeader())
                        .param("leadId", "7")
                        .param("subject", "Won prospect")
                        .param("status", "active")
                        .param("startDate", "2027-01-01")
                        .param("endDate", "2027-02-01")
                        .param("amount", "100.00")
                        .param("allFiles", "[]")
                        .param("folderId", ""))
                .andExpect(status().isOk());

        verify(contractService, never()).convertWonLead(any(), eq(7), any(), eq(false));
    }

    @Test
    @WithMockUser(username = "employee", roles = "EMPLOYEE")
    void postConversionDerivesCustomerFromLeadAndCreatesContract() throws Exception {
        User employee = activeUser(12);
        Customer linkedCustomer = new Customer();
        linkedCustomer.setCustomerId(43);
        Lead lead = wonLead(linkedCustomer);
        lead.setEmployee(employee);
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(12);
        when(userService.findById(12)).thenReturn(employee);
        when(contractService.findWonLeadForConversion(7, 12, false)).thenReturn(lead);
        when(contractService.findByLeadId(7)).thenReturn(null);
        when(contractService.convertWonLead(any(Contract.class), eq(7), eq(employee), eq(false)))
                .thenAnswer(invocation -> {
                    Contract submitted = invocation.getArgument(0);
                    submitted.setContractId(88);
                    return submitted;
                });

        mockMvc.perform(post("/employee/contract/create")
                        .with(csrf().asHeader())
                        .param("leadId", "7")
                        .param("customerId", "999")
                        .param("subject", "Won prospect")
                        .param("status", "active")
                        .param("startDate", "2027-01-01")
                        .param("endDate", "2027-02-01")
                        .param("amount", "100.00")
                        .param("allFiles", "[]")
                        .param("folderId", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/employee/contract/my-contracts"));

        verify(contractService).convertWonLead(any(Contract.class), eq(7), eq(employee), eq(false));
        verify(customerService, never()).findByCustomerId(999);
    }

    @Test
    @WithMockUser(username = "employee", roles = "EMPLOYEE")
    void postConversionRejectsLeadThatIsNoLongerWon() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(12);
        when(userService.findById(12)).thenReturn(activeUser(12));
        when(contractService.findWonLeadForConversion(7, 12, false))
                .thenThrow(new IllegalArgumentException("Only a WON lead can be converted into a contract"));

        mockMvc.perform(post("/employee/contract/create")
                        .with(csrf().asHeader())
                        .param("leadId", "7")
                        .param("subject", "Won prospect")
                        .param("status", "active")
                        .param("startDate", "2027-01-01")
                        .param("endDate", "2027-02-01")
                        .param("amount", "100.00")
                        .param("allFiles", "[]")
                        .param("folderId", ""))
                .andExpect(status().isOk());

        verify(contractService, never()).convertWonLead(any(), eq(7), any(), eq(false));
    }

    @Test
    @WithMockUser(username = "employee", roles = "EMPLOYEE")
    void standaloneContractCreationStillUsesSelectedCustomer() throws Exception {
        User employee = activeUser(12);
        Customer customer = new Customer();
        customer.setCustomerId(43);
        customer.setUser(employee);
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(12);
        when(userService.findById(12)).thenReturn(employee);
        when(customerService.findByCustomerId(43)).thenReturn(customer);
        when(contractService.save(any(Contract.class))).thenAnswer(invocation -> {
            Contract submitted = invocation.getArgument(0);
            submitted.setContractId(89);
            return submitted;
        });

        mockMvc.perform(post("/employee/contract/create")
                        .with(csrf().asHeader())
                        .param("customerId", "43")
                        .param("subject", "Standalone agreement")
                        .param("status", "active")
                        .param("startDate", "2027-01-01")
                        .param("endDate", "2027-02-01")
                        .param("amount", "100.00")
                        .param("allFiles", "[]")
                        .param("folderId", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/employee/contract/my-contracts"));

        verify(customerService).findByCustomerId(43);
        verify(contractService).save(any(Contract.class));
        verify(contractService, never()).convertWonLead(any(), anyInt(), any(), anyBoolean());
    }

    @Test
    @WithMockUser(username = "customer", roles = "CUSTOMER")
    void customerCannotAccessContractConversionEndpoint() throws Exception {
        mockMvc.perform(get("/employee/contract/create").param("leadId", "7"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/access-denied"));
    }

    private User activeUser(int id) {
        User user = new User();
        user.setId(id);
        user.setStatus("active");
        return user;
    }

    private Lead wonLead(Customer customer) {
        Lead lead = new Lead();
        lead.setLeadId(7);
        lead.setName("Won prospect");
        lead.setPipelineStage(PipelineStage.WON);
        lead.setCustomer(customer);
        return lead;
    }
}
