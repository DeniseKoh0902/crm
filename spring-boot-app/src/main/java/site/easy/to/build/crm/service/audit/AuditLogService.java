package site.easy.to.build.crm.service.audit;

import org.springframework.security.core.Authentication;
import site.easy.to.build.crm.entity.AuditLog;

import java.util.List;

/** Module 1, UC-5 Audit User Activity: records who did what and when, and searches the records. */
public interface AuditLogService {

    /** Action types recorded by the CRM (UC-5 description). */
    List<String> ACTIONS = List.of(
            "LOGIN", "LOGIN_FAILED", "LOGOUT",
            "CREATE_CUSTOMER", "UPDATE_CUSTOMER", "DELETE_CUSTOMER", "MERGE_CUSTOMERS",
            "IMPORT_CSV", "EXPORT_CSV",
            "CREATE_SEGMENT", "UPDATE_SEGMENT", "DELETE_SEGMENT",
            "CREATE_USER", "CHANGE_USER_ROLE", "CHANGE_USER_STATUS",
            "SUBMIT_CONTRACT", "APPROVE_CONTRACT", "REJECT_CONTRACT", "CLOSE_CONTRACT");

    void record(String username, String action, String target, String details);

    /** Same as {@link #record(String, String, String, String)}, taking the user from the login. */
    void record(Authentication authentication, String action, String target, String details);

    /** Number of entries on one page of search results. */
    int PAGE_SIZE = 50;

    /**
     * One page of the entries matching every filter that is set, newest first.
     * @throws IllegalArgumentException if the end date is before the start date
     */
    List<AuditLog> search(AuditFilter filter);

    /** Number of entries matching the filters on all pages. */
    long count(AuditFilter filter);
}
