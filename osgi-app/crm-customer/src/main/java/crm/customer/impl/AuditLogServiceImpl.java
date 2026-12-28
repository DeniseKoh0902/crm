package crm.customer.impl;

import crm.api.customer.AuditEntry;
import crm.api.customer.AuditLogService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * UC-5 Audit User Activity. Published as AuditLogService by OSGI-INF/auditlog.xml.
 * Entries are kept in memory for now; they will move to MySQL through crm-persistence.
 */
public class AuditLogServiceImpl implements AuditLogService {

    private final List<AuditEntry> entries = new CopyOnWriteArrayList<>();
    private final AtomicLong nextId = new AtomicLong(1);

    @Override
    public void record(String username, String action, String target, String details) {
        if (username == null || action == null) {
            throw new IllegalArgumentException("username and action are required");
        }
        entries.add(new AuditEntry(nextId.getAndIncrement(), username, action,
                                   target, details, LocalDateTime.now()));
    }

    @Override
    public List<AuditEntry> search(String username, String action,
                                   LocalDate from, LocalDate to, String keyword) {
        if (from != null && to != null && to.isBefore(from)) {
            throw new IllegalArgumentException("End date must be on or after the start date.");
        }
        List<AuditEntry> result = new ArrayList<>();
        for (AuditEntry e : entries) {
            LocalDate day = e.getTime().toLocalDate();
            if (username != null && !e.getUsername().equalsIgnoreCase(username)) continue;
            if (action != null && !e.getAction().equals(action)) continue;
            if (from != null && day.isBefore(from)) continue;
            if (to != null && day.isAfter(to)) continue;
            if (keyword != null && !e.toString().toLowerCase().contains(keyword.toLowerCase())) continue;
            result.add(e);
        }
        result.sort(Comparator.comparing(AuditEntry::getTime)
                              .thenComparing(AuditEntry::getId).reversed());
        return result;
    }
}
