package site.easy.to.build.crm.service.lead.scoring;

import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.repository.LeadActionRepository;
import site.easy.to.build.crm.repository.LeadRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;

import static site.easy.to.build.crm.service.lead.scoring.LeadScoringPolicy.*;

/**
 * Processes leads in pages of 100. A refresh currently performs one latest-action
 * MAX query and one lead save per lead, plus the paged lead query. If that query
 * volume becomes a bottleneck, consider batching the aggregate query; retain the
 * existing lead_id index unless measurements show a need to revisit indexing.
 */
@Service
public class LeadScoringServiceImpl implements LeadScoringService {
    static final int BATCH_SIZE = 100;

    private final LeadRepository leadRepository;
    private final LeadActionRepository leadActionRepository;
    private final Clock clock;
    private final EntityManager entityManager;

    public LeadScoringServiceImpl(LeadRepository leadRepository,
                                  LeadActionRepository leadActionRepository,
                                  Clock clock,
                                  EntityManager entityManager) {
        this.leadRepository = leadRepository;
        this.leadActionRepository = leadActionRepository;
        this.clock = clock;
        this.entityManager = entityManager;
    }

    @Override
    public int calculateScore(Lead lead, LocalDateTime mostRecentActionAt, LocalDateTime now) {
        if (lead == null) {
            return 0;
        }
        int score = statusPoints(lead.getStatus());

        if (lead != null && (hasText(lead.getPhone())
                || (lead.getCustomer() != null && hasText(lead.getCustomer().getPhone())))) {
            score += PHONE_POINTS;
        }
        if (lead != null && lead.getCustomer() != null && hasText(lead.getCustomer().getEmail())) {
            score += CUSTOMER_EMAIL_POINTS;
        }

        score += activityPoints(mostRecentActionAt, now);
        return Math.min(score, MAX_SCORE);
    }

    @Override
    public void recalculate(Lead lead) {
        if (lead == null || lead.getLeadId() <= 0) {
            return;
        }
        LocalDateTime updatedAt = LocalDateTime.now(clock);
        LocalDateTime mostRecentActionAt = leadActionRepository
                .findMostRecentTimestampByLeadId(lead.getLeadId());
        lead.setLeadScore(calculateScore(lead, mostRecentActionAt, updatedAt));
        lead.setScoreUpdatedAt(updatedAt);
        leadRepository.save(lead);
    }

    @Override
    public void recalculateLead(int leadId) {
        Lead lead = leadRepository.findByLeadId(leadId);
        if (lead != null) {
            recalculate(lead);
        }
    }

    @Override
    @Transactional
    public int recalculateForCustomer(int customerId) {
        Pageable pageable = firstBatch();
        int updatedCount = 0;
        Page<Lead> batch;
        do {
            batch = leadRepository.findByCustomerCustomerId(customerId, pageable);
            for (Lead lead : batch.getContent()) {
                recalculate(lead);
                updatedCount++;
            }
            // Keep the transaction atomic while releasing this page from the persistence context.
            entityManager.flush();
            for (Lead lead : batch.getContent()) {
                entityManager.detach(lead);
            }
            pageable = batch.hasNext() ? batch.nextPageable() : pageable;
        } while (batch.hasNext());
        return updatedCount;
    }

    @Override
    public int refreshAllScores() {
        Pageable pageable = firstBatch();
        int updatedCount = 0;
        Page<Lead> batch;
        do {
            batch = leadRepository.findAll(pageable);
            for (Lead lead : batch.getContent()) {
                recalculate(lead);
                updatedCount++;
            }
            pageable = batch.hasNext() ? batch.nextPageable() : pageable;
        } while (batch.hasNext());
        return updatedCount;
    }

    private Pageable firstBatch() {
        return PageRequest.of(0, BATCH_SIZE, Sort.by(Sort.Direction.ASC, "leadId"));
    }

    private int statusPoints(String status) {
        if (status == null) {
            return 0;
        }
        return switch (status.trim().toLowerCase(Locale.ROOT)) {
            case "scheduled" -> SCHEDULED_STATUS_POINTS;
            case "meeting-to-schedule" -> MEETING_TO_SCHEDULE_STATUS_POINTS;
            case "assign-to-sales" -> ASSIGN_TO_SALES_STATUS_POINTS;
            default -> 0;
        };
    }

    private int activityPoints(LocalDateTime mostRecentActionAt, LocalDateTime now) {
        if (mostRecentActionAt == null || now == null || mostRecentActionAt.isAfter(now)) {
            return 0;
        }
        Duration age = Duration.between(mostRecentActionAt, now);
        if (age.compareTo(RECENT_ACTIVITY_WINDOW) <= 0) {
            return ACTIVITY_WITHIN_7_DAYS_POINTS;
        }
        if (age.compareTo(ACTIVITY_30_DAY_WINDOW) <= 0) {
            return ACTIVITY_8_TO_30_DAYS_POINTS;
        }
        if (age.compareTo(ACTIVITY_90_DAY_WINDOW) <= 0) {
            return ACTIVITY_31_TO_90_DAYS_POINTS;
        }
        return 0;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
