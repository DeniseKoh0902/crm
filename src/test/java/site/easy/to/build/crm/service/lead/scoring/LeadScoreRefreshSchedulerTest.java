package site.easy.to.build.crm.service.lead.scoring;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeadScoreRefreshSchedulerTest {
    @Mock private LeadScoringService leadScoringService;

    @Test
    void startupRunsInitialRefreshAndStopEndsTheLifecycle() throws InterruptedException {
        CountDownLatch refreshStarted = new CountDownLatch(1);
        when(leadScoringService.refreshAllScores()).thenAnswer(invocation -> {
            refreshStarted.countDown();
            return 3;
        });
        LeadScoreRefreshScheduler scheduler = scheduler(Clock.fixed(
                Instant.parse("2026-12-15T04:00:00Z"), ZoneId.of("Asia/Kuala_Lumpur")), 25, 100);

        scheduler.start();

        assertTrue(refreshStarted.await(2, TimeUnit.SECONDS));
        assertTrue(scheduler.isRunning());
        scheduler.stop();

        assertFalse(scheduler.isRunning());
        verify(leadScoringService, times(1)).refreshAllScores();
    }

    @Test
    void failedRefreshRetriesThenRecoveryResetsFailureState() throws InterruptedException {
        CountDownLatch recovered = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        when(leadScoringService.refreshAllScores()).thenAnswer(invocation -> {
            if (calls.incrementAndGet() == 1) {
                throw new IllegalStateException("temporary failure");
            }
            recovered.countDown();
            return 1;
        });
        LeadScoreRefreshScheduler scheduler = scheduler(Clock.fixed(
                Instant.parse("2026-12-15T04:00:00Z"), ZoneId.of("Asia/Kuala_Lumpur")), 20, 80);

        scheduler.start();

        assertTrue(recovered.await(2, TimeUnit.SECONDS));
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (scheduler.consecutiveFailures() != 0 && System.nanoTime() < deadline) {
            Thread.sleep(5);
        }
        assertEquals(0, scheduler.consecutiveFailures());
        scheduler.stop();
        verify(leadScoringService, times(2)).refreshAllScores();
    }

    @Test
    void shutdownCancelsAPendingRetry() throws InterruptedException {
        CountDownLatch failedRefresh = new CountDownLatch(1);
        doAnswer(invocation -> {
            failedRefresh.countDown();
            throw new IllegalStateException("temporary failure");
        }).when(leadScoringService).refreshAllScores();
        LeadScoreRefreshScheduler scheduler = scheduler(Clock.systemUTC(), 5000, 10000);

        scheduler.start();
        assertTrue(failedRefresh.await(2, TimeUnit.SECONDS));
        scheduler.stop();

        Thread.sleep(100);
        assertFalse(scheduler.isRunning());
        verify(leadScoringService, times(1)).refreshAllScores();
    }

    @Test
    void retryDelayUsesBoundedExponentialBackoff() {
        assertEquals(100, LeadScoreRefreshScheduler.retryDelayMillis(1, 100, 350));
        assertEquals(200, LeadScoreRefreshScheduler.retryDelayMillis(2, 100, 350));
        assertEquals(350, LeadScoreRefreshScheduler.retryDelayMillis(3, 100, 350));
        assertEquals(350, LeadScoreRefreshScheduler.retryDelayMillis(10, 100, 350));
    }

    @Test
    void dailyRefreshTargetsTheNextLocalMidnight() {
        ZoneId kualaLumpur = ZoneId.of("Asia/Kuala_Lumpur");
        assertEquals(1, LeadScoreRefreshScheduler.delayUntilNextMidnightMillis(
                ZonedDateTime.of(2026, 12, 15, 23, 59, 59, 999_000_000, kualaLumpur)));
        assertEquals(TimeUnit.DAYS.toMillis(1), LeadScoreRefreshScheduler.delayUntilNextMidnightMillis(
                ZonedDateTime.of(2026, 12, 15, 0, 0, 0, 0, kualaLumpur)));
    }

    @Test
    void localMidnightDelayAccountsForDaylightSavingTransitions() {
        ZoneId newYork = ZoneId.of("America/New_York");
        assertEquals(TimeUnit.HOURS.toMillis(23), LeadScoreRefreshScheduler.delayUntilNextMidnightMillis(
                ZonedDateTime.of(2026, 3, 8, 0, 0, 0, 0, newYork)));
        assertEquals(TimeUnit.HOURS.toMillis(25), LeadScoreRefreshScheduler.delayUntilNextMidnightMillis(
                ZonedDateTime.of(2026, 11, 1, 0, 0, 0, 0, newYork)));
    }

    private LeadScoreRefreshScheduler scheduler(Clock clock, long initialRetryDelay, long maximumRetryDelay) {
        return new LeadScoreRefreshScheduler(leadScoringService, clock, initialRetryDelay, maximumRetryDelay);
    }
}
