package site.easy.to.build.crm.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One recorded user action (Module 1, UC-5 Audit User Activity). Read-only once saved. */
@Entity
@Table(name = "audit_log")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "username", nullable = false, length = 255)
    private String username;

    @Column(name = "action", nullable = false, length = 50)
    private String action;          // e.g. "CREATE_CUSTOMER"

    @Column(name = "target", length = 255)
    private String target;          // e.g. "Customer #12"

    @Column(name = "details", length = 500)
    private String details;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public AuditLog() {
    }

    public AuditLog(String username, String action, String target, String details, LocalDateTime createdAt) {
        this.username = username;
        this.action = action;
        this.target = target;
        this.details = details;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getAction() { return action; }
    public String getTarget() { return target; }
    public String getDetails() { return details; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
