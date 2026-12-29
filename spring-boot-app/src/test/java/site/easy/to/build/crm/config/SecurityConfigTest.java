package site.easy.to.build.crm.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import site.easy.to.build.crm.config.oauth2.CustomOAuth2UserService;
import site.easy.to.build.crm.config.oauth2.OAuthLoginSuccessHandler;
import site.easy.to.build.crm.controller.SurveyController;
import site.easy.to.build.crm.service.ticket.SurveyService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Tests the login redirects with the real SecurityConfig (no database needed). */
@WebMvcTest(SurveyController.class)
@Import(SecurityConfig.class)
class SecurityConfigTest {

    private static final String SITE = "http://localhost";

    @Autowired private MockMvc mvc;
    @MockBean private OAuthLoginSuccessHandler oAuthLoginSuccessHandler;
    @MockBean private CustomOAuth2UserService customOAuth2UserService;
    @MockBean private CrmUserDetails crmUserDetails;
    @MockBean private CustomerUserDetails customerUserDetails;
    @MockBean private SurveyService surveyService;
    @MockBean private AuthenticationUtils authenticationUtils;
    @MockBean private UserService userService;

    private final MockHttpSession session = new MockHttpSession();

    @BeforeEach
    void setUp() {
        when(customerUserDetails.loadUserByUsername(any())).thenThrow(new UsernameNotFoundException("unknown"));
        when(crmUserDetails.loadUserByUsername(any())).thenThrow(new UsernameNotFoundException("unknown"));
        // The provider clears the password after each login, so every call needs a new object
        doAnswer(call -> account("ana@example.com", "CUSTOMER")).when(customerUserDetails).loadUserByUsername("ana@example.com");
        doAnswer(call -> account("boss", "MANAGER")).when(crmUserDetails).loadUserByUsername("boss");
    }

    @Test
    void loggedOutVisitorOfACustomerPageGoesToTheCustomerLogin() throws Exception {
        open("/customer/ticket/5", "/customer-login");
        open("/customer/my-tickets", "/customer-login");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/employee/ticket/assigned-tickets", "/employee/customer/my-customers",
            "/employee/ticket/manager/survey-results", "/manager/all-users"})
    void everythingElseGoesToTheStaffLogin(String url) throws Exception {
        open(url, "/login");
        // Also for a request that does not ask for HTML
        mvc.perform(get(url).accept("application/json")).andExpect(redirectedUrl(SITE + "/login"));
        mvc.perform(get(url).header("X-Requested-With", "XMLHttpRequest")).andExpect(redirectedUrl(SITE + "/login"));
    }

    @Test
    void customerLandsOnTheTicketFromTheEmail() throws Exception {
        open("/customer/ticket/5", "/customer-login");
        login("/customer-login", "ana@example.com", SITE + "/customer/ticket/5?continue");
    }

    @Test
    void customerStillLandsOnTheTicketAfterAWrongPassword() throws Exception {
        open("/customer/ticket/5", "/customer-login");
        mvc.perform(post("/customer-login").session(session).with(csrf()).param("username", "ana@example.com").param("password", "wrong"))
                .andExpect(redirectedUrl("/customer-login"));
        login("/customer-login", "ana@example.com", SITE + "/customer/ticket/5?continue");
    }

    @Test
    void normalCustomerLoginGoesHome() throws Exception {
        login("/customer-login", "ana@example.com", "/");
    }

    @Test
    void customerLoginGoesHomeAfterAStaffPageWasOpened() throws Exception {
        open("/employee/ticket/assigned-tickets", "/login");
        login("/customer-login", "ana@example.com", "/");
    }

    @Test
    void staffLoginAlwaysGoesHome() throws Exception {
        open("/customer/ticket/5", "/customer-login");
        login("/login", "boss", "/");
    }

    @Test
    void resultsPageIsForManagersOnly() throws Exception {
        mvc.perform(get("/employee/ticket/manager/survey-results").with(user("worker").roles("EMPLOYEE")))
                .andExpect(redirectedUrl("/access-denied"));
        mvc.perform(get("/employee/ticket/manager/survey-results").with(user("ana").roles("CUSTOMER")))
                .andExpect(redirectedUrl("/access-denied"));
    }

    private void open(String url, String expectedLoginPage) throws Exception {
        mvc.perform(get(url).session(session).accept("text/html"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl(SITE + expectedLoginPage));
    }

    private void login(String url, String username, String expectedPage) throws Exception {
        mvc.perform(post(url).session(session).with(csrf()).param("username", username).param("password", "test"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl(expectedPage));
    }

    private UserDetails account(String username, String role) {
        return User.withUsername(username).password(new BCryptPasswordEncoder(4).encode("test")).roles(role).build();
    }
}
