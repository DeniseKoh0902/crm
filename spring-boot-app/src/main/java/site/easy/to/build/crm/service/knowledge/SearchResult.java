package site.easy.to.build.crm.service.knowledge;

import site.easy.to.build.crm.entity.KnowledgeArticle;

import java.util.List;

/** One article that was found, with its score and a short extract of its content. */
public record SearchResult(KnowledgeArticle article, int score, List<TextPart> extract) {
}
