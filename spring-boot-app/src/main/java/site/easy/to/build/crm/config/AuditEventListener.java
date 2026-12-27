package site.easy.to.build.crm.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.authentication.event.LogoutSuccessEvent;
import org.springframework.stereotype.Component;
import site.easy.to.build.crm.service.audit.AuditLogService;

/**
 * Records logins and logouts in the audit log (UC-5) from the events Spring Security publishes.
 * A failure to write the audit entry never blocks the login itself.
 */
@Component
public class AuditEventListener {

    private static final Logger log = LoggerFactory.getLogger(AuditEventListener.class);

    private final AuditLogService auditLogService;

    public AuditEventListener(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @EventListener
    public void onLoginSuccess(AuthenticationSuccessEvent event) {
        safeRecord(() -> auditLogService.record(event.getAuthentication(), "LOGIN", "-", "Logged in"));
    }

    @EventListener
    public void onLoginFailure(AbstractAuthenticationFailureEvent event) {
        String reason = event.getException().getClass().getSimpleName();
        safeRecord(() -> auditLogService.record(event.getAuthentication().getName(), "LOGIN_FAILED", "-", reason));
    }

    @EventListener
    public void onLogout(LogoutSuccessEvent event) {
        safeRecord(() -> auditLogService.record(event.getAuthentication(), "LOGOUT", "-", "Logged out"));
    }

    private void safeRecord(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            log.warn("Could not write audit log entry: {}", e.getMessage());
        }
    }
}
