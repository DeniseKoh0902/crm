package site.easy.to.build.crm.controller;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import site.easy.to.build.crm.entity.AuditLog;
import site.easy.to.build.crm.service.audit.AuditFilter;
import site.easy.to.build.crm.service.audit.AuditLogService;

import java.time.LocalDate;
import java.util.List;

/**
 * Module 1, UC-5 Audit User Activity page.
 * Under /manager/**, so SecurityConfig allows only ROLE_MANAGER; others get the access denied page.
 */
@Controller
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @GetMapping("/manager/audit-log")
    public String showAuditLog(@RequestParam(required = false) String username,
                               @RequestParam(required = false) String action,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                               @RequestParam(required = false) String keyword,
                               @RequestParam(defaultValue = "0") int page,
                               Model model) {
        AuditFilter filter = new AuditFilter(username, action, from, to, keyword);
        filter.setPage(page);
        long total = 0;
        try {
            List<AuditLog> entries = auditLogService.search(filter);
            model.addAttribute("entries", entries);
            total = auditLogService.count(filter);
        } catch (IllegalArgumentException e) {
            model.addAttribute("entries", List.of());
            model.addAttribute("errorMessage", e.getMessage());
        }
        model.addAttribute("total", total);
        model.addAttribute("pages", (total + AuditLogService.PAGE_SIZE - 1) / AuditLogService.PAGE_SIZE);
        model.addAttribute("filter", filter);
        model.addAttribute("actions", AuditLogService.ACTIONS);
        return "audit/audit-log";
    }
}
