package site.easy.to.build.crm.service.knowledge;

import site.easy.to.build.crm.entity.KnowledgeArticle;

import java.util.List;

/** Module 3, UC-15 Search Knowledge Base. */
public interface KnowledgeBaseService {

    List<String> CATEGORIES = List.of("Account", "Billing", "Tickets", "Contracts");

    String TOO_SHORT_MESSAGE = "Please enter at least 2 characters.";
    String NO_RESULTS_MESSAGE = "No articles found. Try different keywords.";

    /**
     * Finds articles, best score first, then newest first. The list is empty if nothing matches.
     * @param category one category, or empty for all categories
     * @param staff    true for staff, who also see internal articles
     * @throws IllegalArgumentException if the search is too short; the message can be shown to the user
     */
    List<SearchResult> search(String searchText, String category, boolean staff);

    /** The article, or null if it does not exist or this user may not see it. */
    KnowledgeArticle getArticle(int id, boolean staff);
}
