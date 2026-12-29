package site.easy.to.build.crm.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import site.easy.to.build.crm.entity.*;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Unit tests for the pipeline board page, UC-6 (no database needed). */
class PipelineControllerTest {

    private LeadService leadService;
    private ContractService contractService;
    private User user;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        leadService = mock(LeadService.class);
        contractService = mock(ContractService.class);
        UserService userService = mock(UserService.class);
        AuthenticationUtils authenticationUtils = mock(AuthenticationUtils.class);

        user = new User();
        user.setId(2);
        user.setStatus("active");
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(2);
        when(userService.findById(2)).thenReturn(user);
        when(leadService.findPipelineLeads(anyInt(), anyBoolean(), anyInt()))
                .thenReturn(new PageImpl<>(List.of(lead(11, PipelineStage.NEW), lead(12, PipelineStage.PROPOSAL)), PageRequest.of(0, 50), 2));

        mvc = MockMvcBuilders.standaloneSetup(new PipelineController(leadService, contractService, userService, authenticationUtils)).build();
    }

    // ---- board ----

    @Test
    @SuppressWarnings("unchecked")
    void boardShowsAllSixColumns() throws Exception {
        Map<String, Object> model = openBoard("ROLE_EMPLOYEE");

        Map<PipelineStage, List<Lead>> columns = (Map<PipelineStage, List<Lead>>) model.get("columns");
        assertThat(columns.keySet()).containsExactly(PipelineStage.values());
        assertThat(columns.get(PipelineStage.PROPOSAL)).extracting(Lead::getLeadId).containsExactly(12);
        assertThat(columns.get(PipelineStage.WON)).isEmpty();
        assertThat(model.get("openStages")).isEqualTo(List.of(PipelineStage.NEW, PipelineStage.QUALIFIED,
                PipelineStage.PROPOSAL, PipelineStage.NEGOTIATION));
    }

    @Test
    void boardShowsOnlyAllowedLeads() throws Exception {
        openBoard("ROLE_EMPLOYEE");
        verify(leadService).findPipelineLeads(2, false, 1);

        openBoard("ROLE_MANAGER");
        verify(leadService).findPipelineLeads(2, true, 1);
    }

    @Test
    void boardMarksLinkedLeads() throws Exception {
        when(contractService.findByLeadId(12)).thenReturn(new Contract());

        assertThat(openBoard("ROLE_EMPLOYEE").get("linkedLeadIds")).isEqualTo(Set.of(12));
    }

    @ParameterizedTest
    @CsvSource({"3,3", "-1,-1", "abc,1", "'',1", "99999999999999999999,2147483647", "-99999999999999999999,1"})
    void boardAcceptsAnyPageText(String page, int asked) throws Exception {
        mvc.perform(get("/employee/pipeline").param("page", page).principal(loginAs("ROLE_EMPLOYEE")))
                .andExpect(view().name("pipeline/board"));

        verify(leadService).findPipelineLeads(2, false, asked);
    }

    // ---- move ----

    @Test
    void moveReturnsToTheSamePageWithSuccessMessage() throws Exception {
        mvc.perform(move("PROPOSAL").param("page", "2"))
                .andExpect(redirectedUrl("/employee/pipeline?page=2"))
                .andExpect(flash().attribute("successMessage", "The lead is in the PROPOSAL stage."));

        verify(leadService).moveStage(11, "PROPOSAL", 2, false);
    }

    @Test
    void refusedMoveReturnsToTheSamePageWithTheReason() throws Exception {
        moveFailsWith(new IllegalArgumentException("Invalid pipeline stage."));

        mvc.perform(move("CLOSED").param("page", "2"))
                .andExpect(redirectedUrl("/employee/pipeline?page=2"))
                .andExpect(flash().attribute("errorMessage", "Invalid pipeline stage."));
    }

    @Test
    void missingStageIsPassedToTheService() throws Exception {
        mvc.perform(post("/employee/pipeline/move").param("leadId", "11").principal(loginAs("ROLE_EMPLOYEE")))
                .andExpect(redirectedUrl("/employee/pipeline?page=1"));

        verify(leadService).moveStage(11, null, 2, false);
    }

    @Test
    void historyFailureShowsTryAgain() throws Exception {
        moveFailsWith(new DataIntegrityViolationException("no history"));

        mvc.perform(move("PROPOSAL"))
                .andExpect(flash().attribute("errorMessage", "The stage could not be changed. Please try again."));
    }

    @Test
    void moveOfSomeoneElsesLeadShowsAccessDenied() throws Exception {
        moveFailsWith(new AccessDeniedException("not yours"));

        mvc.perform(move("PROPOSAL")).andExpect(view().name("error/access-denied"));
    }

    @Test
    void moveUnknownLeadShowsNotFound() throws Exception {
        moveFailsWith(new NoSuchElementException());

        mvc.perform(move("PROPOSAL")).andExpect(view().name("error/not-found"));
    }

    @Test
    void inactiveUserCannotOpenTheBoardOrMove() throws Exception {
        user.setStatus("inactive");

        mvc.perform(get("/employee/pipeline").principal(loginAs("ROLE_EMPLOYEE")))
                .andExpect(view().name("error/account-inactive"));
        mvc.perform(move("PROPOSAL")).andExpect(view().name("error/account-inactive"));
        verifyNoInteractions(leadService);
    }

    // ---- helpers ----

    private Map<String, Object> openBoard(String role) throws Exception {
        return mvc.perform(get("/employee/pipeline").principal(loginAs(role)))
                .andExpect(view().name("pipeline/board")).andReturn().getModelAndView().getModel();
    }

    private MockHttpServletRequestBuilder move(String stage) {
        return post("/employee/pipeline/move").param("leadId", "11").param("stage", stage).principal(loginAs("ROLE_EMPLOYEE"));
    }

    private void moveFailsWith(RuntimeException e) {
        doThrow(e).when(leadService).moveStage(anyInt(), any(), anyInt(), anyBoolean());
    }

    private static UsernamePasswordAuthenticationToken loginAs(String role) {
        return new UsernamePasswordAuthenticationToken("user", "pw", AuthorityUtils.createAuthorityList(role));
    }

    private static Lead lead(int id, PipelineStage stage) {
        Lead lead = new Lead();
        lead.setLeadId(id);
        lead.setPipelineStage(stage);
        return lead;
    }
}
