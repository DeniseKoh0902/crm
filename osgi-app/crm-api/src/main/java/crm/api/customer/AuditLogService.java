package crm.api.customer;

import java.time.LocalDate;
import java.util.List;

/** Provided by crm-customer (Module 1). UC-5 Audit User Activity. */
public interface AuditLogService {

    void record(String username, String action, String target, String details);

    /** Any filter may be null, meaning "no filter". Newest first. */
    List<AuditEntry> search(String username, String action,
                            LocalDate from, LocalDate to, String keyword);
}
