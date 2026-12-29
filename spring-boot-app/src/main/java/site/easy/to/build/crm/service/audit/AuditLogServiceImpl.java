package site.easy.to.build.crm.service.audit;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import site.easy.to.build.crm.entity.AuditLog;
import site.easy.to.build.crm.repository.AuditLogRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class AuditLogServiceImpl implements AuditLogService {

    private static final int MAX_DETAILS = 500;
    private static final int MAX_TEXT = 255;

    private final AuditLogRepository auditLogRepository;

    public AuditLogServiceImpl(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Override
    public void record(String username, String action, String target, String details) {
        if (isBlank(username) || isBlank(action)) {
            throw new IllegalArgumentException("username and action are required");
        }
        auditLogRepository.save(new AuditLog(
                cut(username.trim(), MAX_TEXT),
                cut(action.trim(), 50),
                cut(trimToNull(target), MAX_TEXT),
                cut(trimToNull(details), MAX_DETAILS),
                LocalDateTime.now()));
    }

    @Override
    public void record(Authentication authentication, String action, String target, String details) {
        record(usernameOf(authentication), action, target, details);
    }

    @Override
    public List<AuditLog> search(AuditFilter filter) {
        AuditFilter f = filter == null ? new AuditFilter() : filter;
        if (f.getFrom() != null && f.getTo() != null && f.getTo().isBefore(f.getFrom())) {
            throw new IllegalArgumentException("End date must be on or after the start date.");
        }
        Sort newestFirst = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        return auditLogRepository.findAll(matching(f), PageRequest.of(f.getPage(), PAGE_SIZE, newestFirst)).getContent();
    }

    @Override
    public long count(AuditFilter filter) {
        return auditLogRepository.count(matching(filter == null ? new AuditFilter() : filter));
    }

    /** Builds the WHERE clause from the filters that are set. */
    static Specification<AuditLog> matching(AuditFilter f) {
        return (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();
            if (!isBlank(f.getUsername())) {
                where.add(cb.equal(cb.lower(root.get("username")), f.getUsername().trim().toLowerCase()));
            }
            if (!isBlank(f.getAction())) {
                where.add(cb.equal(root.get("action"), f.getAction().trim()));
            }
            if (f.getFrom() != null) {
                where.add(cb.greaterThanOrEqualTo(root.get("createdAt"), f.getFrom().atStartOfDay()));
            }
            if (f.getTo() != null) {
                where.add(cb.lessThan(root.get("createdAt"), f.getTo().plusDays(1).atStartOfDay()));
            }
            if (!isBlank(f.getKeyword())) {
                String pattern = "%" + f.getKeyword().trim().toLowerCase() + "%";
                List<Predicate> anyField = new ArrayList<>();
                for (String field : new String[]{"username", "action", "target", "details"}) {
                    Expression<String> value = cb.lower(root.get(field));
                    anyField.add(cb.like(value, pattern));
                }
                where.add(cb.or(anyField.toArray(new Predicate[0])));
            }
            return cb.and(where.toArray(new Predicate[0]));
        };
    }

    /** Staff log in with a username, customers with their email, Google users through OAuth2. */
    static String usernameOf(Authentication authentication) {
        if (authentication == null) {
            return "anonymous";
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof OAuth2User oAuth2User) {
            Object email = oAuth2User.getAttribute("email");
            if (email != null) {
                return email.toString();
            }
        }
        return authentication.getName();
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static String trimToNull(String s) {
        return isBlank(s) ? null : s.trim();
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
