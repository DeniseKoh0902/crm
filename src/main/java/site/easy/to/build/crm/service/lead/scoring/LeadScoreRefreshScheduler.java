package site.easy.to.build.crm.service.lead.scoring;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * Runs an initial score backfill and schedules the next refresh at local
 * midnight without enabling Spring's global @Scheduled processing.
 */
@Component
@ConditionalOnProperty(prefix = "app.lead-scoring.refresh", name = "enabled", havingValue = "true", matchIfMissing = true)
public class LeadScoreRefreshScheduler implements SmartLifecycle {
    private static final Logger logger = LoggerFactory.getLogger(LeadScoreRefreshScheduler.class);

    private final LeadScoringService leadScoringService;
    private final Clock clock;
    private final long initialRetryDelayMillis;
    private final long maximumRetryDelayMillis;
    private volatile boolean running;
    private ScheduledExecutorService executorService;
    private volatile int consecutiveFailures;

    public LeadScoreRefreshScheduler(LeadScoringService leadScoringService,
                                     Clock clock,
                                     @Value("${app.lead-scoring.refresh.retry.initial-delay-ms:60000}") long initialRetryDelayMillis,
                                     @Value("${app.lead-scoring.refresh.retry.maximum-delay-ms:900000}") long maximumRetryDelayMillis) {
        if (initialRetryDelayMillis <= 0 || maximumRetryDelayMillis < initialRetryDelayMillis) {
            throw new IllegalArgumentException("Retry delays must be positive and maximum delay must be at least the initial delay");
        }
        this.leadScoringService = leadScoringService;
        this.clock = clock;
        this.initialRetryDelayMillis = initialRetryDelayMillis;
        this.maximumRetryDelayMillis = maximumRetryDelayMillis;
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "lead-score-refresh");
            thread.setDaemon(true);
            return thread;
        };
        executorService = Executors.newSingleThreadScheduledExecutor(threadFactory);
        running = true;
        executorService.execute(this::refreshAndScheduleNext);
    }

    private void refreshAndScheduleNext() {
        long delayMillis;
        try {
            int updated = leadScoringService.refreshAllScores();
            logger.info("Lead score refresh completed for {} leads.", updated);
            consecutiveFailures = 0;
            ZonedDateTime now = ZonedDateTime.now(clock);
            delayMillis = delayUntilNextMidnightMillis(now);
        } catch (RuntimeException exception) {
            consecutiveFailures++;
            delayMillis = retryDelayMillis(consecutiveFailures, initialRetryDelayMillis, maximumRetryDelayMillis);
            logger.error("Lead score refresh failed; retrying in {} ms (consecutive failure {}).",
                    delayMillis, consecutiveFailures, exception);
        }

        synchronized (this) {
            if (!running || executorService == null || executorService.isShutdown()) {
                return;
            }
            executorService.schedule(this::refreshAndScheduleNext, delayMillis, TimeUnit.MILLISECONDS);
        }
    }

    static long delayUntilNextMidnightMillis(ZonedDateTime now) {
        ZonedDateTime nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.getZone());
        return Math.max(0, Duration.between(now, nextMidnight).toMillis());
    }

    static long retryDelayMillis(int consecutiveFailures, long initialDelayMillis, long maximumDelayMillis) {
        if (consecutiveFailures <= 0) {
            return 0;
        }
        long delay = initialDelayMillis;
        for (int retry = 1; retry < consecutiveFailures && delay < maximumDelayMillis; retry++) {
            if (delay > maximumDelayMillis / 2) {
                return maximumDelayMillis;
            }
            delay *= 2;
        }
        return Math.min(delay, maximumDelayMillis);
    }

    int consecutiveFailures() {
        return consecutiveFailures;
    }

    @Override
    public synchronized void stop() {
        running = false;
        if (executorService != null) {
            executorService.shutdownNow();
            executorService = null;
        }
    }

    @Override
    public void stop(Runnable callback) {
        stop();
        callback.run();
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE - 1;
    }
}
