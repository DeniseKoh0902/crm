package site.easy.to.build.crm.controller;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import site.easy.to.build.crm.entity.TicketSurvey;
import site.easy.to.build.crm.service.ticket.SurveyService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.util.List;

/** Module 3, UC-14 survey results. SecurityConfig allows URLs with /manager/ for managers only. */
@Controller
@RequestMapping("/employee/ticket/manager")
public class SurveyController {

    private final SurveyService surveyService;
    private final AuthenticationUtils authenticationUtils;
    private final UserService userService;

    public SurveyController(SurveyService surveyService, AuthenticationUtils authenticationUtils, UserService userService) {
        this.surveyService = surveyService;
        this.authenticationUtils = authenticationUtils;
        this.userService = userService;
    }

    @GetMapping("/survey-results")
    public String showResults(Model model, Authentication authentication) {
        if (userService.findById(authenticationUtils.getLoggedInUserId(authentication)).isInactiveUser()) {
            return "error/account-inactive";
        }
        List<TicketSurvey> surveys = surveyService.getAllSurveys();
        model.addAttribute("surveys", surveys);
        model.addAttribute("average", surveyService.getAverageText(surveys));
        return "ticket/survey-results";
    }
}
