package site.easy.to.build.crm.controller;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import site.easy.to.build.crm.entity.KnowledgeArticle;
import site.easy.to.build.crm.service.knowledge.KnowledgeBaseService;
import site.easy.to.build.crm.service.knowledge.SearchResult;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.util.List;

/**
 * Module 3, UC-15 Search Knowledge Base. Staff and customers share the same pages.
 * SecurityConfig allows /employee/ URLs for staff only and /customer/ URLs for customers only.
 */
@Controller
public class KnowledgeBaseController {

    private static final String STAFF_URL = "/employee/knowledge-base";
    private static final String CUSTOMER_URL = "/customer/knowledge-base";

    private final KnowledgeBaseService knowledgeBaseService;
    private final AuthenticationUtils authenticationUtils;
    private final UserService userService;

    public KnowledgeBaseController(KnowledgeBaseService knowledgeBaseService, AuthenticationUtils authenticationUtils,
                                   UserService userService) {
        this.knowledgeBaseService = knowledgeBaseService;
        this.authenticationUtils = authenticationUtils;
        this.userService = userService;
    }

    @GetMapping(STAFF_URL)
    public String staffSearch(@RequestParam(value = "q", required = false) String q,
                              @RequestParam(value = "category", defaultValue = "") String category,
                              Model model, Authentication authentication) {
        if (isInactive(authentication)) {
            return "error/account-inactive";
        }
        return showSearch(q, category, true, model);
    }

    @GetMapping(STAFF_URL + "/{id}")
    public String staffArticle(@PathVariable("id") int id, @RequestParam(value = "q", required = false) String q,
                               @RequestParam(value = "category", defaultValue = "") String category,
                               Model model, Authentication authentication) {
        if (isInactive(authentication)) {
            return "error/account-inactive";
        }
        return showArticle(id, q, category, true, model);
    }

    @GetMapping(CUSTOMER_URL)
    public String customerSearch(@RequestParam(value = "q", required = false) String q,
                                 @RequestParam(value = "category", defaultValue = "") String category, Model model) {
        return showSearch(q, category, false, model);
    }

    @GetMapping(CUSTOMER_URL + "/{id}")
    public String customerArticle(@PathVariable("id") int id, @RequestParam(value = "q", required = false) String q,
                                  @RequestParam(value = "category", defaultValue = "") String category, Model model) {
        return showArticle(id, q, category, false, model);
    }

    private String showSearch(String q, String category, boolean staff, Model model) {
        addPageAttributes(q, category, staff, model);
        model.addAttribute("categories", KnowledgeBaseService.CATEGORIES);
        // On the first visit there is no q in the URL, so only the form is shown
        if (q != null) {
            try {
                List<SearchResult> results = knowledgeBaseService.search(q, category, staff);
                model.addAttribute("results", results);
                if (results.isEmpty()) {
                    model.addAttribute("infoMessage", KnowledgeBaseService.NO_RESULTS_MESSAGE);
                }
            } catch (IllegalArgumentException e) {
                model.addAttribute("errorMessage", e.getMessage());
            }
        }
        return "knowledge/search";
    }

    private String showArticle(int id, String q, String category, boolean staff, Model model) {
        KnowledgeArticle article = knowledgeBaseService.getArticle(id, staff);
        if (article == null) {
            return "error/not-found";
        }
        addPageAttributes(q, category, staff, model);
        model.addAttribute("article", article);
        return "knowledge/article";
    }

    /** q and category fill in the form again and build the "Back to results" link. */
    private void addPageAttributes(String q, String category, boolean staff, Model model) {
        model.addAttribute("staff", staff);
        model.addAttribute("baseUrl", staff ? STAFF_URL : CUSTOMER_URL);
        model.addAttribute("q", q);
        model.addAttribute("category", category);
    }

    private boolean isInactive(Authentication authentication) {
        return userService.findById(authenticationUtils.getLoggedInUserId(authentication)).isInactiveUser();
    }
}
