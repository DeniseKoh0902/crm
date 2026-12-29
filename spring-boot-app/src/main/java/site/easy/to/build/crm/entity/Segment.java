package site.easy.to.build.crm.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * A named group of customers (Module 1, UC-1). Only the rules are stored, not the customers,
 * so customers who match later are included automatically.
 */
@Entity
@Table(name = "customer_segment")
public class Segment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Embedded
    private SegmentCriteria criteria;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public Segment() {
    }

    public Segment(String name, SegmentCriteria criteria, LocalDateTime createdAt) {
        this.name = name;
        this.criteria = criteria;
        this.createdAt = createdAt;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public SegmentCriteria getCriteria() { return criteria; }
    public void setCriteria(SegmentCriteria criteria) { this.criteria = criteria; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
