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
import org.springframework.test.web.servlet.MockMvc;
import site.easy.to.build.crm.config.CrmUserDetails;
import site.easy.to.build.crm.config.CustomerUserDetails;
import site.easy.to.build.crm.config.SecurityConfig;
import site.easy.to.build.crm.config.oauth2.CustomOAuth2UserService;
import site.easy.to.build.crm.config.oauth2.OAuthLoginSuccessHandler;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
    @WithMockUser(username = "customer", roles = "CUSTOMER")
    void customerCannotAccessPipelineEndpoint() throws Exception {
        mockMvc.perform(get("/employee/pipeline"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/access-denied"));

        verify(pipelineService, never()).getPipelineBoard(anyInt(), anyBoolean(), any());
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
}
