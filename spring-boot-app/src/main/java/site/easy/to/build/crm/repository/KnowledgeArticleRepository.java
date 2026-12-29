package site.easy.to.build.crm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.KnowledgeArticle;

/** Module 3 help articles. */
@Repository
public interface KnowledgeArticleRepository extends JpaRepository<KnowledgeArticle, Integer> {
}
