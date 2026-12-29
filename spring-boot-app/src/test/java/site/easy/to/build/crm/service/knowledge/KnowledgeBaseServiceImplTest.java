package site.easy.to.build.crm.service.knowledge;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import site.easy.to.build.crm.entity.KnowledgeArticle;
import site.easy.to.build.crm.repository.KnowledgeArticleRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** Unit tests for Module 3, UC-15 Search Knowledge Base (no database needed). */
class KnowledgeBaseServiceImplTest {

    private static final LocalDateTime OLD = LocalDateTime.of(2026, 1, 1, 9, 0);
    private static final LocalDateTime NEW = LocalDateTime.of(2026, 2, 1, 9, 0);

    private KnowledgeArticleRepository articleRepository;
    private KnowledgeBaseServiceImpl service;

    @BeforeEach
    void setUp() {
        articleRepository = mock(KnowledgeArticleRepository.class);
        service = new KnowledgeBaseServiceImpl(articleRepository);
    }

    // Score

    @Test
    void keywordInTitleGives5() {
        stored(article(1, "Password help", "", "Nothing here."));

        assertThat(scoreOf("password")).isEqualTo(5);
    }

    @Test
    void keywordInTagsGives3() {
        stored(article(1, "Help", "login, password", "Nothing here."));

        assertThat(scoreOf("password")).isEqualTo(3);
    }

    @Test
    void everyKeywordInContentGives1() {
        stored(article(1, "Help", null, "A password is secret. Change the password. Password!"));

        assertThat(scoreOf("password")).isEqualTo(3);
    }

    @Test
    void titleAndTagsCountEachKeywordOnlyOnce() {
        stored(article(1, "Password password", "password, password", "Nothing here."));

        assertThat(scoreOf("password")).isEqualTo(5 + 3);
    }

    /** reset: title 5 + content 1. password: title 5 + tags 3 + content 2. */
    @Test
    void mixedExampleAddsEverything() {
        stored(article(1, "Reset your password", "password, login", "Reset the password. Keep the password secret."));

        assertThat(scoreOf("reset password")).isEqualTo(16);
    }

    // Order

    @Test
    void highestScoreIsFirstThenNewest() {
        stored(article(1, "Help", "", "password", "Account", true, true, NEW),
                article(2, "Password", "", "none", "Account", true, true, OLD),
                article(3, "Password", "", "none", "Account", true, true, NEW));

        assertThat(idsOf("password", "", true)).containsExactly(3, 2, 1);
    }

    // Words

    @Test
    void commonWordsAreIgnored() {
        stored(article(1, "How to reset my password", "", "none"), article(2, "How to pay", "", "how to is the my"));

        assertThat(idsOf("how to reset the password", "", true)).containsExactly(1);
        assertThat(scoreOf("how to reset the password")).isEqualTo(10);
    }

    @Test
    void repeatedWordsCountOnce() {
        stored(article(1, "Password", "", "none"));

        assertThat(scoreOf("password PASSWORD, password")).isEqualTo(5);
    }

    @Test
    void onlyWholeWordsMatch() {
        stored(article(1, "Catalog", "blog, login", "The logs are in the catalog."));

        assertThat(service.search("log", "", true)).isEmpty();
    }

    @Test
    void upperCaseAndPunctuationDoNotMatter() {
        stored(article(1, "PassWord", "", "none"));

        assertThat(scoreOf("  ¿pASSwORD?!  ")).isEqualTo(5);
    }

    // Who sees what

    @Test
    void customerFindsOnlyPublicPublishedArticles() {
        storeOneOfEachKind();

        assertThat(idsOf("password", "", false)).containsExactly(1);
    }

    @Test
    void staffAlsoFindInternalButNotUnpublishedArticles() {
        storeOneOfEachKind();

        assertThat(idsOf("password", "", true)).containsExactlyInAnyOrder(1, 2);
    }

    @Test
    void customerOpensOnlyPublicPublishedArticles() {
        storeOneOfEachKind();

        assertThat(service.getArticle(1, false).getId()).isEqualTo(1);
        assertThat(service.getArticle(2, false)).isNull();
        assertThat(service.getArticle(3, false)).isNull();
        assertThat(service.getArticle(4, false)).isNull();
    }

    @Test
    void staffOpenInternalButNotUnpublishedArticles() {
        storeOneOfEachKind();

        assertThat(service.getArticle(1, true).getId()).isEqualTo(1);
        assertThat(service.getArticle(2, true).getId()).isEqualTo(2);
        assertThat(service.getArticle(3, true)).isNull();
        assertThat(service.getArticle(4, true)).isNull();
    }

    @Test
    void unknownArticleIsNull() {
        assertThat(service.getArticle(99, true)).isNull();
    }

    // Category

    @Test
    void categoryFilterKeepsOnlyThatCategory() {
        stored(article(1, "Password", "", "none", "Account", true, true, NEW),
                article(2, "Password", "", "none", "Billing", true, true, OLD));

        assertThat(idsOf("password", "Billing", true)).containsExactly(2);
        assertThat(idsOf("password", "Contracts", true)).isEmpty();
        assertThat(idsOf("password", "", true)).containsExactly(1, 2);
        assertThat(idsOf("password", null, true)).containsExactly(1, 2);
    }

    // Short searches and no results

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "a", " a "})
    void lessThan2CharactersIsRejected(String searchText) {
        assertThatThrownBy(() -> service.search(searchText, "", true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Please enter at least 2 characters.");
    }

    @Test
    void twoCharactersAreAccepted() {
        stored(article(1, "My ID card", "", "none"));

        assertThat(idsOf(" id ", "", true)).containsExactly(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"how to", "the", "??", "invoice"})
    void commonWordsPunctuationOrNoMatchFindNothing(String searchText) {
        stored(article(1, "How to reset the password", "", "How to do it?"));

        assertThat(service.search(searchText, "", true)).isEmpty();
    }

    // Extract

    @Test
    void extractHighlightsOnlyTheKeywords() {
        stored(article(1, "Help", "", "Reset the Password, not the passwords."));

        assertThat(extractOf("reset password")).containsExactly(
                new TextPart("Reset", true), new TextPart(" the ", false),
                new TextPart("Password", true), new TextPart(", not the passwords.", false));
    }

    @Test
    void longContentIsCutAroundTheFirstMatchWithoutHalfWords() {
        String before = "apple ".repeat(50);
        String after = " banana".repeat(50);
        stored(article(1, "Help", "", before + "password" + after));

        List<TextPart> extract = extractOf("password");

        assertThat(extract).contains(new TextPart("password", true));
        assertThat(extract.get(0)).isEqualTo(new TextPart("...", false));
        assertThat(extract.get(extract.size() - 1)).isEqualTo(new TextPart("...", false));
        assertThat(textOf(extract)).matches("\\.\\.\\.(apple )+password( banana)+\\.\\.\\.");
        assertThat(textOf(extract).length()).isBetween(140, 166);
    }

    @Test
    void matchOnlyInTitleShowsTheStartOfTheContent() {
        stored(article(1, "Password", "", "First words. " + "more ".repeat(60)));

        List<TextPart> extract = extractOf("password");

        assertThat(textOf(extract)).startsWith("First words. more").endsWith("...");
        assertThat(extract).noneMatch(TextPart::highlighted);
    }

    @Test
    void veryLongWordsDoNotBreakTheExtract() {
        String longWord = "x".repeat(300);
        stored(article(1, "Help", "", "y".repeat(300) + " " + longWord + " end"));

        assertThat(extractOf(longWord)).contains(new TextPart(longWord, true));
    }

    @Test
    void htmlInContentAndSearchStaysPlainText() {
        stored(article(1, "Help", "", "Type <b>password</b> & <script>alert(1)</script>"));

        assertThat(extractOf("<b>password</b>")).containsExactly(
                new TextPart("Type <", false), new TextPart("b", true), new TextPart(">", false),
                new TextPart("password", true), new TextPart("</", false), new TextPart("b", true),
                new TextPart("> & <script>alert(1)</script>", false));
    }

    private KnowledgeArticle article(int id, String title, String tags, String content) {
        return article(id, title, tags, content, "Account", true, true, NEW);
    }

    private KnowledgeArticle article(int id, String title, String tags, String content, String category,
                                     boolean isPublic, boolean published, LocalDateTime createdAt) {
        return new KnowledgeArticle(id, title, category, tags, content, isPublic, published, createdAt);
    }

    private void storeOneOfEachKind() {
        stored(article(1, "Password", "", "public", "Account", true, true, NEW),
                article(2, "Password", "", "internal", "Account", false, true, NEW),
                article(3, "Password", "", "unpublished", "Account", true, false, NEW),
                article(4, "Password", "", "internal and unpublished", "Account", false, false, NEW));
    }

    private void stored(KnowledgeArticle... articles) {
        when(articleRepository.findAll()).thenReturn(List.of(articles));
        for (KnowledgeArticle article : articles) {
            when(articleRepository.findById(article.getId())).thenReturn(Optional.of(article));
        }
    }

    private List<Integer> idsOf(String searchText, String category, boolean staff) {
        return service.search(searchText, category, staff).stream().map(result -> result.article().getId()).toList();
    }

    private int scoreOf(String searchText) {
        return service.search(searchText, "", true).get(0).score();
    }

    private List<TextPart> extractOf(String searchText) {
        return service.search(searchText, "", true).get(0).extract();
    }

    private String textOf(List<TextPart> parts) {
        return parts.stream().map(TextPart::text).collect(Collectors.joining());
    }
}
