package site.easy.to.build.crm.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import site.easy.to.build.crm.entity.*;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.lead.SalesForecast;
import site.easy.to.build.crm.service.lead.SalesForecastService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Unit tests for the pipeline board (UC-6), the lead outcome (UC-9) and the sales forecast page (UC-10), no database needed. */
class PipelineControllerTest {

    private LeadService leadService;
    private SalesForecastService salesForecastService;
    private ContractService contractService;
    private User user;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        leadService = mock(LeadService.class);
        salesForecastService = mock(SalesForecastService.class);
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

        mvc = MockMvcBuilders.standaloneSetup(new PipelineController(leadService, salesForecastService, contractService, userService, authenticationUtils)).build();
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

    @Test
    void boardShowsTheWinRate() throws Exception {
        assertThat(openBoard("ROLE_EMPLOYEE").get("winRate")).isNull();

        when(leadService.winRate()).thenReturn(new BigDecimal("66.7"));
        assertThat(openBoard("ROLE_EMPLOYEE").get("winRate")).hasToString("66.7");
    }

    @Test
    void winRateText() {
        assertThat(renderWinRate(new BigDecimal("66.7"))).contains(">Win rate: 66.7%<");
        assertThat(renderWinRate(null)).contains(">Win rate: no closed leads yet<");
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

    // ---- outcome (UC-9) ----

    @Test
    void savedOutcomeReturnsToTheLead() throws Exception {
        mvc.perform(outcome("LOST", "Price too high"))
                .andExpect(redirectedUrl("/employee/lead/show/11"))
                .andExpect(flash().attribute("successMessage", "The lead is marked as LOST."));

        verify(leadService).markOutcome(11, "LOST", "Price too high", 2, false);
    }

    @Test
    void refusedOutcomeShowsTheReasonAndKeepsTheInput() throws Exception {
        outcomeFailsWith(new IllegalArgumentException("Invalid lead outcome."));

        mvc.perform(outcome("LOST", "my text"))
                .andExpect(redirectedUrl("/employee/lead/show/11"))
                .andExpect(flash().attribute("errorMessage", "Invalid lead outcome."))
                .andExpect(flash().attribute("outcome", "LOST"))
                .andExpect(flash().attribute("lostReason", "my text"))
                .andExpect(flash().attributeCount(3));
    }

    @Test
    void missingOutcomeAndReasonArePassedToTheService() throws Exception {
        mvc.perform(post("/employee/pipeline/outcome").param("leadId", "11").principal(loginAs("ROLE_MANAGER")))
                .andExpect(redirectedUrl("/employee/lead/show/11"));

        verify(leadService).markOutcome(11, null, null, 2, true);
    }

    @Test
    void outcomeHistoryFailureShowsTryAgain() throws Exception {
        outcomeFailsWith(new DataIntegrityViolationException("no history"));

        mvc.perform(outcome("WON", ""))
                .andExpect(flash().attribute("errorMessage", "The stage could not be changed. Please try again."));
    }

    @Test
    void outcomeOfSomeoneElsesOrUnknownLeadIsRefused() throws Exception {
        outcomeFailsWith(new AccessDeniedException("not yours"));
        mvc.perform(outcome("WON", "")).andExpect(view().name("error/access-denied"));

        outcomeFailsWith(new NoSuchElementException());
        mvc.perform(outcome("WON", "")).andExpect(view().name("error/not-found"));
    }

    // ---- sales forecast (UC-10) ----

    @Test
    void forecastPageOpensWithoutAResult() throws Exception {
        mvc.perform(get("/manager/sales-forecast").principal(loginAs("ROLE_MANAGER")))
                .andExpect(view().name("pipeline/sales-forecast"))
                .andExpect(model().attributeDoesNotExist("forecast", "errorMessage"));
        verifyNoInteractions(salesForecastService);
    }

    @Test
    void generateShowsTheForecast() throws Exception {
        SalesForecast result = new SalesForecast(new BigDecimal("0.00"), List.of(), List.of());
        when(salesForecastService.forecast(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31))).thenReturn(result);

        mvc.perform(generate("2027-01-01", "2027-01-31"))
                .andExpect(model().attribute("forecast", result))
                .andExpect(model().attribute("from", "2027-01-01"))
                .andExpect(model().attribute("to", "2027-01-31"));
    }

    @Test
    void refusedPeriodShowsTheMessage() throws Exception {
        when(salesForecastService.forecast(any(), any())).thenThrow(new IllegalArgumentException("End date must be on or after the start date."));

        mvc.perform(generate("2027-01-31", "2027-01-01"))
                .andExpect(view().name("pipeline/sales-forecast"))
                .andExpect(model().attribute("errorMessage", "End date must be on or after the start date."))
                .andExpect(model().attributeDoesNotExist("forecast"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "2027-02-30", "31/01/2027", "+12027-01-01"})
    void textThatIsNotADateIsPassedAsNull(String from) throws Exception {
        mvc.perform(generate(from, "2027-12-31")).andExpect(view().name("pipeline/sales-forecast"));

        verify(salesForecastService).forecast(null, LocalDate.of(2027, 12, 31));
    }

    @Test
    void inactiveUserCannotSaveAnOutcomeOrOpenTheForecast() throws Exception {
        user.setStatus("inactive");

        mvc.perform(outcome("WON", "")).andExpect(view().name("error/account-inactive"));
        mvc.perform(generate("2027-01-01", "2027-01-31")).andExpect(view().name("error/account-inactive"));
        verifyNoInteractions(leadService, salesForecastService);
    }

    // ---- helpers ----

    private MockHttpServletRequestBuilder outcome(String outcome, String reason) {
        return post("/employee/pipeline/outcome").param("leadId", "11").param("outcome", outcome).param("lostReason", reason)
                .principal(loginAs("ROLE_EMPLOYEE"));
    }

    private void outcomeFailsWith(RuntimeException e) {
        doThrow(e).when(leadService).markOutcome(anyInt(), any(), any(), anyInt(), anyBoolean());
    }

    private MockHttpServletRequestBuilder generate(String from, String to) {
        return get("/manager/sales-forecast").param("from", from).param("to", to).principal(loginAs("ROLE_MANAGER"));
    }

    private Map<String, Object> openBoard(String role) throws Exception {
        return mvc.perform(get("/employee/pipeline").principal(loginAs(role)))
                .andExpect(view().name("pipeline/board")).andReturn().getModelAndView().getModel();
    }

    private static String renderWinRate(BigDecimal winRate) {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);

        Context context = new Context();
        context.setVariable("winRate", winRate);
        return engine.process("pipeline/board", Set.of("p#win-rate"), context);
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
