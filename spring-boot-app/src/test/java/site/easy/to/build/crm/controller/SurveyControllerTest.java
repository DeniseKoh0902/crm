package site.easy.to.build.crm.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.ui.ExtendedModelMap;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.TicketSurvey;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.service.ticket.SurveyService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Unit tests for the UC-14 results page (no database needed). */
class SurveyControllerTest {

    private SurveyService surveyService;
    private User manager;
    private Authentication login;
    private SurveyController controller;

    @BeforeEach
    void setUp() {
        surveyService = mock(SurveyService.class);
        AuthenticationUtils authenticationUtils = mock(AuthenticationUtils.class);
        UserService userService = mock(UserService.class);
        login = mock(Authentication.class);
        manager = new User();
        manager.setStatus("active");
        when(authenticationUtils.getLoggedInUserId(login)).thenReturn(3);
        when(userService.findById(3)).thenReturn(manager);
        controller = new SurveyController(surveyService, authenticationUtils, userService);
    }

    @Test
    void resultsPageGetsTheRatingsAndTheAverage() {
        List<TicketSurvey> surveys = List.of(new TicketSurvey(new Ticket(), 4, null, LocalDateTime.now()));
        when(surveyService.getAllSurveys()).thenReturn(surveys);
        when(surveyService.getAverageText(surveys)).thenReturn("4.0");
        ExtendedModelMap model = new ExtendedModelMap();

        assertThat(controller.showResults(model, login)).isEqualTo("ticket/survey-results");
        assertThat(model.get("surveys")).isEqualTo(surveys);
        assertThat(model.get("average")).isEqualTo("4.0");
    }

    @Test
    void inactiveAccountIsRejected() {
        manager.setStatus("inactive");

        assertThat(controller.showResults(new ExtendedModelMap(), login)).isEqualTo("error/account-inactive");
        verifyNoInteractions(surveyService);
    }
}
