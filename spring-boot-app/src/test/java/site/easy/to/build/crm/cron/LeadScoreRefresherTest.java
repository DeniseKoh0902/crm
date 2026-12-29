package site.easy.to.build.crm.cron;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import site.easy.to.build.crm.service.lead.LeadScoringService;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/** Unit tests for the daily refresh in Module 2, UC-7 Score Leads (no database and no real waiting). */
class LeadScoreRefresherTest {

    private static final long UNTIL_MIDNIGHT = Duration.ofMinutes(90).toMillis();

    private LeadScoringService scoringService;
    private ScheduledExecutorService timer;
    private LeadScoreRefresher refresher;

    @BeforeEach
    void setUp() {
        scoringService = mock(LeadScoringService.class);
        timer = mock(ScheduledExecutorService.class);
        refresher = new LeadScoreRefresher(scoringService, timer,
                Clock.fixed(Instant.parse("2026-06-15T22:30:00Z"), ZoneOffset.UTC));
    }

    @Test
    void firstRefreshRunsWhenTheAppStarts() {
        refresher.start();

        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
        verify(timer).schedule(task.capture(), eq(0L), eq(TimeUnit.MILLISECONDS));
        verifyNoInteractions(scoringService);

        task.getValue().run();
        verify(scoringService).refreshBatch(0);
    }

    @Test
    void refreshGoesThroughAllBatchesThenWaitsForMidnight() {
        when(scoringService.refreshBatch(0)).thenReturn(100);
        when(scoringService.refreshBatch(100)).thenReturn(101);

        refresher.refresh();

        verify(scoringService).refreshBatch(0);
        verify(scoringService).refreshBatch(100);
        verify(scoringService).refreshBatch(101);
        verifyNoMoreInteractions(scoringService);
        assertThat(delays()).containsExactly(UNTIL_MIDNIGHT);
    }

    @Test
    void failedRefreshWaitsLongerEachTimeUpTo15Minutes() {
        when(scoringService.refreshBatch(anyInt())).thenThrow(new IllegalStateException("database is down"));

        for (int i = 0; i < 6; i++) {
            refresher.refresh();
        }

        assertThat(delays()).containsExactly(60_000L, 120_000L, 240_000L, 480_000L, 900_000L, 900_000L);
    }

    @Test
    void waitingTimeStartsAgainAt60SecondsAfterASuccess() {
        when(scoringService.refreshBatch(0))
                .thenThrow(new IllegalStateException()).thenThrow(new IllegalStateException())
                .thenReturn(0)
                .thenThrow(new IllegalStateException());

        for (int i = 0; i < 4; i++) {
            refresher.refresh();
        }

        assertThat(delays()).containsExactly(60_000L, 120_000L, UNTIL_MIDNIGHT, 60_000L);
    }

    @Test
    void timerStopsWithTheApp() {
        refresher.stop();

        verify(timer).shutdownNow();
    }

    @Test
    void noRetryWhileTheAppIsStopping() {
        when(scoringService.refreshBatch(0)).thenThrow(new IllegalStateException());
        when(timer.isShutdown()).thenReturn(true);

        refresher.refresh();

        verify(timer, never()).schedule(any(Runnable.class), anyLong(), any());
    }

    private List<Long> delays() {
        ArgumentCaptor<Long> delay = ArgumentCaptor.forClass(Long.class);
        verify(timer, atLeastOnce()).schedule(any(Runnable.class), delay.capture(), eq(TimeUnit.MILLISECONDS));
        return delay.getAllValues();
    }
}
