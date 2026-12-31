package site.easy.to.build.crm.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import site.easy.to.build.crm.entity.*;
import site.easy.to.build.crm.service.campaign.*;
import site.easy.to.build.crm.service.segment.CustomerSegmentService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Tests for the Module 5 pages, UC-21 and UC-22 (no database needed). */
class CampaignControllerTest {

    private final TestingAuthenticationToken employee = new TestingAuthenticationToken("e", "", "ROLE_EMPLOYEE");
    private final CampaignService campaigns = mock(CampaignService.class);
    private final CustomerSegmentService segments = mock(CustomerSegmentService.class);
    private final User user = new User();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        UserService users = mock(UserService.class);
        AuthenticationUtils authenticationUtils = mock(AuthenticationUtils.class);
        when(authenticationUtils.getLoggedInUserId(any())).thenReturn(2);
        when(users.findById(2)).thenReturn(user);
        user.setStatus("active");
        mvc = MockMvcBuilders.standaloneSetup(new CampaignController(campaigns, segments, users, authenticationUtils)).build();
    }

    @Test
    void savedDraftReturnsToTheListWithAMessage() throws Exception {
        mvc.perform(post("/employee/campaigns/save").principal(employee).param("name", "Promo"))
                .andExpect(redirectedUrl("/employee/campaigns"))
                .andExpect(flash().attribute("successMessage", "Campaign saved as draft"));
        verify(campaigns).saveDraft(argThat(f -> f.getName().equals("Promo")), eq(2), eq(false));
    }

    @Test
    void wrongFieldsShowTheFormAgainWithErrors() throws Exception {
        when(campaigns.saveDraft(any(), anyInt(), anyBoolean())).thenThrow(new CampaignValidationException(Map.of("name", "Too short")));
        mvc.perform(post("/employee/campaigns/save").principal(employee).param("name", "ab"))
                .andExpect(view().name("campaign/campaign-form"))
                .andExpect(model().attribute("errors", Map.of("name", "Too short")));
    }

    @Test
    void previewShowsTheFilledEmail() throws Exception {
        CampaignPreview preview = new CampaignPreview(new Customer(), "Hi Ali");
        when(campaigns.preview(any(), eq(2), eq(false))).thenReturn(preview);
        mvc.perform(post("/employee/campaigns/preview").principal(employee))
                .andExpect(view().name("campaign/campaign-form")).andExpect(model().attribute("preview", preview));
    }

    @Test
    void choosingASegmentLoadsItsRecipients() throws Exception {
        when(segments.findById(9)).thenReturn(new Segment());
        when(campaigns.findRecipients(9)).thenReturn(List.of());
        mvc.perform(get("/employee/campaigns/recipients").param("segmentId", "9").principal(employee))
                .andExpect(view().name("campaign/recipients :: list")).andExpect(model().attribute("recipients", List.of()));
    }

    @Test
    void formStillOpensWhenSegmentsAreNotAvailable() throws Exception {
        when(segments.findAll()).thenThrow(new DataAccessResourceFailureException("x"));
        mvc.perform(get("/employee/campaigns/create").principal(employee))
                .andExpect(view().name("campaign/campaign-form"))
                .andExpect(model().attribute("segments", List.of()))
                .andExpect(model().attribute("segmentsUnavailable", CampaignService.SEGMENTS_UNAVAILABLE));
    }

    @Test
    void sentMissingAndForeignCampaignsCannotBeEdited() throws Exception {
        Campaign sent = new Campaign(user, LocalDateTime.now());
        sent.setStatus(CampaignStatus.SENT);
        when(campaigns.findCampaign(1, 2, false)).thenReturn(sent);
        when(campaigns.findCampaign(2, 2, false)).thenThrow(new NoSuchElementException());
        when(campaigns.findCampaign(3, 2, false)).thenThrow(new AccessDeniedException("x"));
        mvc.perform(get("/employee/campaigns/1/edit").principal(employee)).andExpect(redirectedUrl("/employee/campaigns"));
        mvc.perform(get("/employee/campaigns/2/edit").principal(employee)).andExpect(view().name("error/not-found"));
        mvc.perform(get("/employee/campaigns/3/edit").principal(employee)).andExpect(view().name("error/access-denied"));
    }

    @Test
    void inactiveUserIsBlocked() throws Exception {
        user.setStatus("inactive");
        mvc.perform(post("/employee/campaigns/save").principal(employee)).andExpect(view().name("error/account-inactive"));
        verifyNoInteractions(campaigns);
    }
}
