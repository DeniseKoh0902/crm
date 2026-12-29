package site.easy.to.build.crm.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One help article (Module 3, UC-15 Search Knowledge Base). */
@Entity
@Table(name = "knowledge_article")
public class KnowledgeArticle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "category", nullable = false, length = 50)
    private String category;

    @Column(name = "tags", length = 255)
    private String tags;                // e.g. "password, reset, login"

    @Column(name = "content", nullable = false, columnDefinition = "text")
    private String content;

    @Column(name = "is_public", nullable = false)
    private boolean publicArticle;      // false = internal, staff only

    @Column(name = "published", nullable = false)
    private boolean published;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public KnowledgeArticle() {
    }

    public KnowledgeArticle(Integer id, String title, String category, String tags, String content,
                            boolean publicArticle, boolean published, LocalDateTime createdAt) {
        this.id = id;
        this.title = title;
        this.category = category;
        this.tags = tags;
        this.content = content;
        this.publicArticle = publicArticle;
        this.published = published;
        this.createdAt = createdAt;
    }

    public Integer getId() { return id; }
    public String getTitle() { return title; }
    public String getCategory() { return category; }
    public String getTags() { return tags; }
    public String getContent() { return content; }
    public boolean isPublicArticle() { return publicArticle; }
    public boolean isPublished() { return published; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
