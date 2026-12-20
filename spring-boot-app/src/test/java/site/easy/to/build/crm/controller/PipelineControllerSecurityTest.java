package site.easy.to.build.crm.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import site.easy.to.build.crm.config.CrmUserDetails;
import site.easy.to.build.crm.config.CustomerUserDetails;
import site.easy.to.build.crm.config.SecurityConfig;
import site.easy.to.build.crm.config.oauth2.CustomOAuth2UserService;
import site.easy.to.build.crm.config.oauth2.OAuthLoginSuccessHandler;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.PipelineStage;
import site.easy.to.build.crm.service.pipeline.PipelineBoard;
import site.easy.to.build.crm.service.pipeline.PipelineService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

@WebMvcTest(PipelineController.class)
@Import(SecurityConfig.class)
class PipelineControllerSecurityTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PipelineService pipelineService;
    @MockBean
    private AuthenticationUtils authenticationUtils;
    @MockBean
    private OAuthLoginSuccessHandler oauthLoginSuccessHandler;
    @MockBean
    private CustomOAuth2UserService customOAuth2UserService;
    @MockBean
    private CrmUserDetails crmUserDetails;
    @MockBean
    private CustomerUserDetails customerUserDetails;

    @Test
    @WithMockUser(username = "employee", roles = "EMPLOYEE")
    void employeeCanAccessPipelineEndpoint() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(12);
        when(pipelineService.getPipelineBoard(eq(12), eq(false), any()))
                .thenReturn(emptyBoard());

        mockMvc.perform(get("/employee/pipeline"))
                .andExpect(status().isOk());

        verify(pipelineService).getPipelineBoard(eq(12), eq(false), any());
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void managerCanAccessPipelineEndpoint() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(1);
        when(pipelineService.getPipelineBoard(eq(1), eq(true), any()))
                .thenReturn(emptyBoard());

        mockMvc.perform(get("/employee/pipeline"))
                .andExpect(status().isOk());

        verify(pipelineService).getPipelineBoard(eq(1), eq(true), any());
    }

    @Test
    @WithMockUser(username = "employee", roles = "EMPLOYEE")
    void employeeCanSubmitOutcomeForServiceLevelAssignmentValidation() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(12);

        mockMvc.perform(post("/employee/pipeline/outcome/15")
                        .with(SecurityMockMvcRequestPostProcessors.csrf().asHeader())
                        .param("outcome", "LOST")
                        .param("lostReason", "Budget not approved"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/employee/lead/show/15"));

        verify(pipelineService).updateOutcome(15, PipelineStage.LOST, "Budget not approved", 12, false);
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void blankLostReasonReturnsUsefulFeedbackToLeadDetails() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(1);
        doThrow(new IllegalArgumentException("A lost reason is required"))
                .when(pipelineService).updateOutcome(57, PipelineStage.LOST, "   ", 1, true);

        mockMvc.perform(post("/employee/pipeline/outcome/57")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("outcome", "LOST")
                        .param("lostReason", "   "))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/employee/lead/show/57"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attribute("errorMessage", "A lost reason is required"));
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void missingLostReasonReturnsUsefulFeedbackToLeadDetails() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(1);
        doThrow(new IllegalArgumentException("A lost reason is required"))
                .when(pipelineService).updateOutcome(57, PipelineStage.LOST, null, 1, true);

        mockMvc.perform(post("/employee/pipeline/outcome/57")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("outcome", "LOST"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/employee/lead/show/57"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attribute("errorMessage", "A lost reason is required"));
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void overlengthLostReasonReturnsValidationFeedbackWithoutCallingService() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(1);

        mockMvc.perform(post("/employee/pipeline/outcome/57")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("outcome", "LOST")
                        .param("lostReason", "x".repeat(201)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/employee/lead/show/57"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attribute("errorMessage", "Lost reason must be 200 characters or fewer"));

        verify(pipelineService, never()).updateOutcome(anyInt(), any(), any(), anyInt(), anyBoolean());
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void linkedContractRejectionReturnsFeedbackToLeadDetails() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(1);
        doThrow(new IllegalArgumentException("A lead linked to a contract cannot be marked LOST."))
                .when(pipelineService).updateOutcome(57, PipelineStage.LOST, "Reason", 1, true);

        mockMvc.perform(post("/employee/pipeline/outcome/57")
                        .with(SecurityMockMvcRequestPostProcessors.csrf())
                        .param("outcome", "LOST")
                        .param("lostReason", "Reason"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/employee/lead/show/57"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attribute("errorMessage", "A lead linked to a contract cannot be marked LOST."));
    }

    @Test
    @WithMockUser(username = "employee", roles = "EMPLOYEE")
    void boardProvidesNavigationWhenThereAreMorePages() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(12);
        when(pipelineService.getPipelineBoard(eq(12), eq(false), any()))
                .thenAnswer(invocation -> {
                    Pageable pageable = invocation.getArgument(2);
                    return boardWithTotalElements(pageable, 51);
                });

        mockMvc.perform(get("/employee/pipeline"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Page 1 of 2")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("?page=1")));

        org.mockito.ArgumentCaptor<Pageable> pageable = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(pipelineService).getPipelineBoard(eq(12), eq(false), pageable.capture());
        org.junit.jupiter.api.Assertions.assertEquals(50, pageable.getValue().getPageSize());
        org.junit.jupiter.api.Assertions.assertEquals(0, pageable.getValue().getPageNumber());
    }

    @Test
    @WithMockUser(username = "employee", roles = "EMPLOYEE")
    void leadCardDisplaysPriorityScoreWithTheExistingBootstrapBadgeStyle() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(12);
        Lead scoredLead = new Lead();
        scoredLead.setLeadId(15);
        scoredLead.setName("Scored lead");
        scoredLead.setStatus("scheduled");
        scoredLead.setPipelineStage(PipelineStage.NEW);
        scoredLead.setLeadScore(78);
        when(pipelineService.getPipelineBoard(eq(12), eq(false), any()))
                .thenReturn(boardWithLead(scoredLead));

        mockMvc.perform(get("/employee/pipeline"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("badge badge-info")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Lead Priority Score:")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("78")));
    }

    @Test
    @WithMockUser(username = "customer", roles = "CUSTOMER")
    void customerCannotAccessPipelineEndpoint() throws Exception {
        mockMvc.perform(get("/employee/pipeline"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/access-denied"));

        verify(pipelineService, never()).getPipelineBoard(anyInt(), anyBoolean(), any());
    }

    // ---- CL-7 labels (Phase 4.5) ----

    @Test
    @WithMockUser(username = "employee", roles = "EMPLOYEE")
    void convertedLeadShowsContractLinkedLabelWithoutMoveControls() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(12);
        when(pipelineService.getPipelineBoard(eq(12), eq(false), any()))
                .thenReturn(boardWithLead(namedLead(15, PipelineStage.WON), java.util.Set.of(15)));

        mockMvc.perform(get("/employee/pipeline"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Contract linked")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("pending data-owner review"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("/employee/pipeline/move/15"))));
    }

    @Test
    @WithMockUser(username = "manager", roles = "MANAGER")
    void legacyContractLinkedLeadShowsPendingReviewLabelWithoutMoveControlsLeg2() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(1);
        when(pipelineService.getPipelineBoard(eq(1), eq(true), any()))
                .thenReturn(boardWithLead(namedLead(16, PipelineStage.NEW), java.util.Set.of(16)));

        mockMvc.perform(get("/employee/pipeline"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Contract linked")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Legacy stage — pending data-owner review")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("/employee/pipeline/move/16"))));
    }

    @Test
    @WithMockUser(username = "employee", roles = "EMPLOYEE")
    void ordinaryLeadKeepsMoveControlsAndHasNoContractLabel() throws Exception {
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(12);
        when(pipelineService.getPipelineBoard(eq(12), eq(false), any()))
                .thenReturn(boardWithLead(namedLead(17, PipelineStage.QUALIFIED), java.util.Set.of()));

        mockMvc.perform(get("/employee/pipeline"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/employee/pipeline/move/17")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Contract linked"))));
    }

    private Lead namedLead(int id, PipelineStage stage) {
        Lead lead = new Lead();
        lead.setLeadId(id);
        lead.setName("Lead " + id);
        lead.setStatus("scheduled");
        lead.setPipelineStage(stage);
        return lead;
    }

    private PipelineBoard boardWithLead(Lead lead, java.util.Set<Integer> contractLinkedLeadIds) {
        EnumMap<PipelineStage, List<Lead>> leads = new EnumMap<>(PipelineStage.class);
        for (PipelineStage stage : PipelineStage.values()) {
            leads.put(stage, new ArrayList<>());
        }
        leads.get(lead.getPipelineStage()).add(lead);
        return new PipelineBoard(new PageImpl<>(List.of(lead), PageRequest.of(0, 50), 1), leads, contractLinkedLeadIds);
    }

    private PipelineBoard emptyBoard() {
        return boardWithTotalElements(PageRequest.of(0, 50), 0);
    }

    private PipelineBoard boardWithTotalElements(Pageable pageable, long totalElements) {
        EnumMap<PipelineStage, List<site.easy.to.build.crm.entity.Lead>> leads =
                new EnumMap<>(PipelineStage.class);
        for (PipelineStage stage : PipelineStage.values()) {
            leads.put(stage, new ArrayList<>());
        }
        return new PipelineBoard(new PageImpl<>(List.of(), pageable, totalElements), leads);
    }

    private PipelineBoard boardWithLead(Lead lead) {
        EnumMap<PipelineStage, List<Lead>> leads = new EnumMap<>(PipelineStage.class);
        for (PipelineStage stage : PipelineStage.values()) {
            leads.put(stage, new ArrayList<>());
        }
        leads.get(lead.getPipelineStage()).add(lead);
        return new PipelineBoard(new PageImpl<>(List.of(lead), PageRequest.of(0, 50), 1), leads);
    }
}
