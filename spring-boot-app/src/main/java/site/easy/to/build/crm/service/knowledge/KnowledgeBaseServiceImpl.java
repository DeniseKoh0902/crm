package site.easy.to.build.crm.service.knowledge;

import org.springframework.stereotype.Service;
import site.easy.to.build.crm.entity.KnowledgeArticle;
import site.easy.to.build.crm.repository.KnowledgeArticleRepository;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class KnowledgeBaseServiceImpl implements KnowledgeBaseService {

    private static final int MIN_LENGTH = 2;
    private static final int TITLE_POINTS = 5;
    private static final int TAG_POINTS = 3;
    private static final int CONTENT_POINTS = 1;

    private static final int EXTRACT_LENGTH = 160;
    /** How much text the extract shows before the first match. */
    private static final int EXTRACT_BEFORE = 60;

    /** A word is a group of letters and digits. Everything else (spaces, punctuation) separates words. */
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");

    private static final Set<String> COMMON_WORDS = Set.of(
            "a", "an", "and", "are", "as", "at", "be", "can", "do", "does", "for", "from", "how", "i", "in", "is",
            "it", "me", "my", "of", "on", "or", "the", "this", "to", "was", "what", "when", "where", "why", "with",
            "you", "your");

    private final KnowledgeArticleRepository articleRepository;

    public KnowledgeBaseServiceImpl(KnowledgeArticleRepository articleRepository) {
        this.articleRepository = articleRepository;
    }

    @Override
    public List<SearchResult> search(String searchText, String category, boolean staff) {
        String text = searchText == null ? "" : searchText.trim();
        if (text.length() < MIN_LENGTH) {
            throw new IllegalArgumentException(TOO_SHORT_MESSAGE);
        }

        Set<String> keywords = new LinkedHashSet<>(words(text));    // a set keeps each word once
        keywords.removeAll(COMMON_WORDS);

        List<SearchResult> results = new ArrayList<>();
        for (KnowledgeArticle article : articleRepository.findAll()) {
            if (canSee(article, staff) && isInCategory(article, category)) {
                int score = score(article, keywords);
                if (score > 0) {
                    results.add(new SearchResult(article, score, extract(article.getContent(), keywords)));
                }
            }
        }

        Comparator<SearchResult> byScore = Comparator.comparing(SearchResult::score);
        Comparator<SearchResult> byDate = Comparator.comparing(result -> result.article().getCreatedAt());
        results.sort(byScore.reversed().thenComparing(byDate.reversed()));
        return results;
    }

    @Override
    public KnowledgeArticle getArticle(int id, boolean staff) {
        return articleRepository.findById(id).filter(article -> canSee(article, staff)).orElse(null);
    }

    /** Nobody sees unpublished articles. Only staff see internal ones. */
    private static boolean canSee(KnowledgeArticle article, boolean staff) {
        return article.isPublished() && (staff || article.isPublicArticle());
    }

    private static boolean isInCategory(KnowledgeArticle article, String category) {
        return category == null || category.isBlank() || category.equals(article.getCategory());
    }

    private static int score(KnowledgeArticle article, Set<String> keywords) {
        List<String> titleWords = words(article.getTitle());
        List<String> tagWords = words(article.getTags());
        List<String> contentWords = words(article.getContent());

        int score = 0;
        for (String keyword : keywords) {
            if (titleWords.contains(keyword)) {
                score += TITLE_POINTS;
            }
            if (tagWords.contains(keyword)) {
                score += TAG_POINTS;
            }
            score += CONTENT_POINTS * Collections.frequency(contentWords, keyword);
        }
        return score;
    }

    /** Splits a text into lowercase words. */
    private static List<String> words(String text) {
        List<String> words = new ArrayList<>();
        Matcher matcher = WORD.matcher(text == null ? "" : text);
        while (matcher.find()) {
            words.add(matcher.group().toLowerCase(Locale.ROOT));
        }
        return words;
    }

    /** About 160 characters around the first keyword, or the start of the content if no keyword is in it. */
    private static List<TextPart> extract(String content, Set<String> keywords) {
        String text = content.replaceAll("\\s+", " ").trim();

        int matchStart = 0;
        int matchEnd = 0;
        Matcher matcher = WORD.matcher(text);
        while (matcher.find()) {
            if (isKeyword(matcher.group(), keywords)) {
                matchStart = matcher.start();
                matchEnd = matcher.end();
                break;
            }
        }

        int start = Math.max(0, matchStart - EXTRACT_BEFORE);
        int end = Math.min(text.length(), Math.max(start + EXTRACT_LENGTH, matchEnd));
        // Move both ends to a space, so that no word is cut in half
        if (start > 0) {
            int space = text.indexOf(' ', start - 1);
            start = space >= 0 && space < matchStart ? space + 1 : matchStart;
        }
        if (end < text.length()) {
            int space = text.lastIndexOf(' ', end);
            end = space > start && space >= matchEnd ? space : end;
        }

        List<TextPart> parts = new ArrayList<>();
        if (start > 0) {
            parts.add(new TextPart("...", false));
        }
        parts.addAll(highlight(text.substring(start, end), keywords));
        if (end < text.length()) {
            parts.add(new TextPart("...", false));
        }
        return parts;
    }

    /** Cuts the text into parts, so that every keyword is a highlighted part of its own. */
    private static List<TextPart> highlight(String text, Set<String> keywords) {
        List<TextPart> parts = new ArrayList<>();
        int done = 0;       // the text before this position is already in the list
        Matcher matcher = WORD.matcher(text);
        while (matcher.find()) {
            if (isKeyword(matcher.group(), keywords)) {
                if (matcher.start() > done) {
                    parts.add(new TextPart(text.substring(done, matcher.start()), false));
                }
                parts.add(new TextPart(matcher.group(), true));
                done = matcher.end();
            }
        }
        if (done < text.length()) {
            parts.add(new TextPart(text.substring(done), false));
        }
        return parts;
    }

    private static boolean isKeyword(String word, Set<String> keywords) {
        return keywords.contains(word.toLowerCase(Locale.ROOT));
    }
}
