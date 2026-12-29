package site.easy.to.build.crm.cron;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import site.easy.to.build.crm.service.lead.LeadScoringService;

import java.time.Clock;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Refreshes the scores of all leads when the app starts and every midnight (UC-7).
 * It has its own timer because @EnableScheduling would stop the app from starting (see ContractExpirationChecker).
 */
@Component
public class LeadScoreRefresher {

    private static final Logger log = LoggerFactory.getLogger(LeadScoreRefresher.class);
    private static final Duration FIRST_RETRY = Duration.ofSeconds(60);
    private static final Duration LONGEST_RETRY = Duration.ofMinutes(15);

    private final LeadScoringService leadScoringService;
    private final ScheduledExecutorService timer;
    private final Clock clock;
    private Duration nextRetry = FIRST_RETRY;

    @Autowired
    public LeadScoreRefresher(LeadScoringService leadScoringService) {
        this(leadScoringService, Executors.newSingleThreadScheduledExecutor(), Clock.systemDefaultZone());
    }

    // For tests, which need their own timer and time
    LeadScoreRefresher(LeadScoringService leadScoringService, ScheduledExecutorService timer, Clock clock) {
        this.leadScoringService = leadScoringService;
        this.timer = timer;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        runAfter(Duration.ZERO);
    }

    @PreDestroy
    public void stop() {
        timer.shutdownNow();
    }

    void refresh() {
        try {
            int lastLeadId = 0;
            do {
                lastLeadId = leadScoringService.refreshBatch(lastLeadId);
            } while (lastLeadId != 0);
            nextRetry = FIRST_RETRY;
            runAfter(untilMidnight());
        } catch (RuntimeException e) {
            if (timer.isShutdown()) {
                return; // the app is stopping
            }
            log.error("Could not refresh the lead scores. Trying again in {} seconds.", nextRetry.toSeconds(), e);
            runAfter(nextRetry);
            nextRetry = nextRetry.multipliedBy(2);
            if (nextRetry.compareTo(LONGEST_RETRY) > 0) {
                nextRetry = LONGEST_RETRY;
            }
        }
    }

    private void runAfter(Duration delay) {
        timer.schedule(this::refresh, delay.toMillis(), TimeUnit.MILLISECONDS);
    }

    private Duration untilMidnight() {
        ZonedDateTime now = ZonedDateTime.now(clock);
        return Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(clock.getZone()));
    }
}
