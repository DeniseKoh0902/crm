package site.easy.to.build.crm.service.lead;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.repository.LeadActionRepository;
import site.easy.to.build.crm.repository.LeadRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;

@Service
public class LeadScoringServiceImpl implements LeadScoringService {

    private static final int BATCH_SIZE = 100;
    private static final int MAX_SCORE = 100;

    private final LeadRepository leadRepository;
    private final LeadActionRepository leadActionRepository;
    private final Clock clock;

    @Autowired
    public LeadScoringServiceImpl(LeadRepository leadRepository, LeadActionRepository leadActionRepository) {
        this(leadRepository, leadActionRepository, Clock.systemDefaultZone());
    }

    // For tests, which need a fixed date
    LeadScoringServiceImpl(LeadRepository leadRepository, LeadActionRepository leadActionRepository, Clock clock) {
        this.leadRepository = leadRepository;
        this.leadActionRepository = leadActionRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public int calculateScore(int leadId) {
        leadRepository.flush(); // write unsaved changes first, so the queries below can see them
        Lead lead = leadRepository.findByLeadId(leadId);
        if (lead == null) {
            throw new NoSuchElementException("Lead not found.");
        }
        return updateScore(lead);
    }

    @Override
    @Transactional
    public void recalculateForCustomer(int customerId) {
        leadRepository.flush();
        leadRepository.findByCustomerCustomerId(customerId).forEach(this::updateScore);
    }

    @Override
    @Transactional
    public int refreshBatch(int afterLeadId) {
        // The leads are locked before anything else is read, so an old score cannot replace a newer one
        List<Lead> leads = leadRepository.findBatchForUpdate(afterLeadId, PageRequest.of(0, BATCH_SIZE));
        leads.forEach(this::updateScore);
        return leads.isEmpty() ? 0 : leads.get(leads.size() - 1).getLeadId();
    }

    private int updateScore(Lead lead) {
        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime latestAction = leadActionRepository.findLatestActionTime(lead.getLeadId());
        int score = Math.min(MAX_SCORE, statusPoints(lead.getStatus()) + contactPoints(lead)
                + activityPoints(latestAction, now.toLocalDate()));

        leadRepository.updateScore(lead.getLeadId(), score, now);
        // The query does not change the loaded lead, so give it the new score too
        lead.setLeadScore(score);
        lead.setScoreUpdatedAt(now);
        return score;
    }

    private int statusPoints(String status) {
        if (status == null) {
            return 0;
        }
        return switch (status.toLowerCase(Locale.ROOT)) { // Google Calendar saves "Scheduled"
            case "scheduled" -> 40;
            case "meeting-to-schedule" -> 30;
            case "assign-to-sales" -> 20;
            default -> 0;
        };
    }

    private int contactPoints(Lead lead) {
        Customer customer = lead.getCustomer();
        int points = 0;
        if (hasText(lead.getPhone()) || (customer != null && hasText(customer.getPhone()))) {
            points += 15;
        }
        if (customer != null && hasText(customer.getEmail())) {
            points += 15;
        }
        return points;
    }

    // Counts calendar days, so a score can only get older at midnight, when all scores are refreshed
    private int activityPoints(LocalDateTime latestAction, LocalDate today) {
        if (latestAction == null) {
            return 0;
        }
        long days = ChronoUnit.DAYS.between(latestAction.toLocalDate(), today);
        if (days < 0 || days > 90) {
            return 0;
        }
        if (days <= 7) {
            return 30;
        }
        return days <= 30 ? 20 : 10;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
