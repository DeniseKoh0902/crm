package site.easy.to.build.crm.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.core.Authentication;
import org.springframework.ui.ExtendedModelMap;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.templateresolver.StringTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import site.easy.to.build.crm.entity.KnowledgeArticle;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.service.knowledge.KnowledgeBaseService;
import site.easy.to.build.crm.service.knowledge.SearchResult;
import site.easy.to.build.crm.service.knowledge.TextPart;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Unit tests for the UC-15 pages (no database needed). Some tests also build the real HTML page. */
class KnowledgeBaseControllerTest {

    private KnowledgeBaseService knowledgeBaseService;
    private User employee;
    private Authentication login;
    private KnowledgeBaseController controller;
    private ExtendedModelMap model;

    @BeforeEach
    void setUp() {
        knowledgeBaseService = mock(KnowledgeBaseService.class);
        AuthenticationUtils authenticationUtils = mock(AuthenticationUtils.class);
        UserService userService = mock(UserService.class);
        login = mock(Authentication.class);
        model = new ExtendedModelMap();

        employee = new User();
        employee.setStatus("active");
        when(authenticationUtils.getLoggedInUserId(login)).thenReturn(3);
        when(userService.findById(3)).thenReturn(employee);

        controller = new KnowledgeBaseController(knowledgeBaseService, authenticationUtils, userService);
    }

    @Test
    void inactiveAccountIsRejectedEverywhere() {
        employee.setStatus("inactive");

        assertThat(controller.staffSearch("password", "", model, login)).isEqualTo("error/account-inactive");
        assertThat(controller.staffArticle(1, null, "", model, login)).isEqualTo("error/account-inactive");
        verifyNoInteractions(knowledgeBaseService);
    }

    @Test
    void firstVisitShowsOnlyTheForm() {
        String html = page(controller.customerSearch(null, "", model));

        assertThat(html).contains("All categories").doesNotContain("alert-danger", ">Results<", "No articles found");
        verifyNoInteractions(knowledgeBaseService);
    }

    @Test
    void scoreAndInternalLabelAreShownToStaff() {
        SearchResult result = new SearchResult(article(false), 20, List.of(new TextPart("Hello", false)));
        when(knowledgeBaseService.search("password", "", true)).thenReturn(List.of(result));

        String html = page(controller.staffSearch("password", "", model, login));

        assertThat(html).contains("Score: 20").contains(">Internal<");
    }

    @Test
    void scoreIsNotShownToCustomers() {
        SearchResult result = new SearchResult(article(true), 20, List.of(new TextPart("Hello", false)));
        when(knowledgeBaseService.search("password", "", false)).thenReturn(List.of(result));

        String html = page(controller.customerSearch("password", "", model));

        assertThat(html).contains("Reset &lt;i&gt;", "Hello").doesNotContain("Score", ">Internal<");
    }

    @Test
    void searchAndCategoryAreKeptAndHtmlIsPlainText() {
        String q = "\"><script>alert(1)</script>";
        SearchResult result = new SearchResult(article(true), 1,
                List.of(new TextPart("<b>", false), new TextPart("script", true)));
        when(knowledgeBaseService.search(q, "Billing", false)).thenReturn(List.of(result));

        String html = page(controller.customerSearch(q, "Billing", model));

        assertThat(html).contains("value=\"&quot;&gt;&lt;script&gt;alert(1)&lt;/script&gt;\"")
                .contains("<option value=\"Billing\" selected=\"selected\">")
                .contains("<p>&lt;b&gt;<mark>script</mark></p>")
                .contains("href=\"/customer/knowledge-base/1?q=%22%3E%3Cscript%3E")
                .contains("&amp;category=Billing\"")
                .doesNotContain("<script>alert(1)");
    }

    @Test
    void tooShortSearchShowsTheReason() {
        when(knowledgeBaseService.search("a", "", true)).thenThrow(new IllegalArgumentException("Too short"));

        String html = page(controller.staffSearch("a", "", model, login));

        assertThat(html).contains("Too short", "value=\"a\"").doesNotContain(">Results<");
    }

    @Test
    void noResultsShowsTheMessage() {
        when(knowledgeBaseService.search("xyz", "", true)).thenReturn(List.of());

        String html = page(controller.staffSearch("xyz", "", model, login));

        assertThat(html).contains("No articles found. Try different keywords.");
    }

    @Test
    void articlePageShowsPlainTextAndGoesBackToTheSameSearch() {
        when(knowledgeBaseService.getArticle(1, true)).thenReturn(article(false));

        String html = page(controller.staffArticle(1, "reset password", "Account", model, login));

        assertThat(html).contains("Line 1\nLine 2 &lt;script&gt;", "2026-01-10", ">Internal<", "Back to results")
                .contains("href=\"/employee/knowledge-base?q=reset%20password&amp;category=Account\"");
    }

    @Test
    void articleOpenedWithoutSearchGoesBackToTheEmptyForm() {
        when(knowledgeBaseService.getArticle(1, false)).thenReturn(article(true));

        String html = page(controller.customerArticle(1, null, "", model));

        assertThat(html).contains("href=\"/customer/knowledge-base\"", "Back to search");
    }

    /** The service returns null for an article that this user may not see. */
    @Test
    void hiddenArticleShowsNotFound() {
        assertThat(controller.customerArticle(6, null, "", model)).isEqualTo("error/not-found");
        assertThat(controller.staffArticle(8, null, "", model, login)).isEqualTo("error/not-found");
        verify(knowledgeBaseService).getArticle(6, false);
        verify(knowledgeBaseService).getArticle(8, true);
    }

    private KnowledgeArticle article(boolean isPublic) {
        return new KnowledgeArticle(1, "Reset <i>", "Account", "password", "Line 1\nLine 2 <script>",
                isPublic, true, LocalDateTime.of(2026, 1, 10, 9, 0));
    }

    /** Builds the page from the real template. The shared header, sidebar and footer are replaced by their file names. */
    private String page(String view) {
        ClassLoaderTemplateResolver pages = new ClassLoaderTemplateResolver();
        pages.setPrefix("templates/");
        pages.setSuffix(".html");
        pages.setCharacterEncoding("UTF-8");
        pages.setResolvablePatterns(Set.of("knowledge/*"));
        pages.setOrder(1);
        StringTemplateResolver sharedParts = new StringTemplateResolver();
        sharedParts.setOrder(2);

        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.addTemplateResolver(pages);
        engine.addTemplateResolver(sharedParts);

        MockServletContext servletContext = new MockServletContext();
        WebContext context = new WebContext(JakartaServletWebApplication.buildApplication(servletContext)
                .buildExchange(new MockHttpServletRequest(servletContext), new MockHttpServletResponse()), Locale.ENGLISH);
        model.addAttribute("home", "/");
        context.setVariables(model);
        return engine.process(view, context).replace("\r\n", "\n");
    }
}
