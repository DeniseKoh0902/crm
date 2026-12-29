package site.easy.to.build.crm.service.audit;

import java.time.LocalDate;

/**
 * Search filters for the audit log (UC-5). Every field is optional: null or blank means "no filter".
 * Bound from the query parameters of the audit log page.
 */
public class AuditFilter {

    private String username;
    private String action;
    private LocalDate from;
    private LocalDate to;
    private String keyword;
    private int page;

    public AuditFilter() {
    }

    public AuditFilter(String username, String action, LocalDate from, LocalDate to, String keyword) {
        this.username = username;
        this.action = action;
        this.from = from;
        this.to = to;
        this.keyword = keyword;
    }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public LocalDate getFrom() { return from; }
    public void setFrom(LocalDate from) { this.from = from; }
    public LocalDate getTo() { return to; }
    public void setTo(LocalDate to) { this.to = to; }
    public String getKeyword() { return keyword; }
    public void setKeyword(String keyword) { this.keyword = keyword; }

    /** Page of results to show; the first page is 0. */
    public int getPage() { return page; }
    public void setPage(int page) { this.page = Math.max(page, 0); }
}
