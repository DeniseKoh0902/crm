package crm.api.customer;

import java.time.LocalDateTime;

/** One recorded user action (UC-5 Audit User Activity). Immutable. */
public class AuditEntry {
    private final long id;
    private final String username;
    private final String action;     // e.g. "CREATE_CUSTOMER"
    private final String target;     // e.g. "Customer #12"
    private final String details;
    private final LocalDateTime time;

    public AuditEntry(long id, String username, String action,
                      String target, String details, LocalDateTime time) {
        this.id = id; this.username = username; this.action = action;
        this.target = target; this.details = details; this.time = time;
    }
    public long getId() { return id; }
    public String getUsername() { return username; }
    public String getAction() { return action; }
    public String getTarget() { return target; }
    public String getDetails() { return details; }
    public LocalDateTime getTime() { return time; }

    @Override public String toString() {
        return time + " | " + username + " | " + action + " | " + target + " | " + details;
    }
}
