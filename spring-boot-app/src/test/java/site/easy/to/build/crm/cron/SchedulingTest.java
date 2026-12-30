package site.easy.to.build.crm.cron;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTask;
import site.easy.to.build.crm.config.SchedulingConfig;
import site.easy.to.build.crm.service.ticket.OverdueTicketService;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Starts a small Spring context with scheduling on (no database needed). */
class SchedulingTest {

    private final OverdueTicketService overdueTicketService = mock(OverdueTicketService.class);

    @Test
    void contextStartsAndOnlyTheOverdueCheckIsScheduledEvery15Minutes() {
        try (AnnotationConfigApplicationContext context = start(Map.of())) {
            assertThat(context.getBean(ContractExpirationChecker.class)).isNotNull();
            assertThat(context.getBean(OverdueTicketChecker.class)).isNotNull();
            assertThat(cronTimes(context)).containsExactly("0 0/15 * * * *");
        }
    }

    @Test
    void environmentVariableChangesTheTime() {
        try (AnnotationConfigApplicationContext context = start(Map.of("SLA_CHECK_CRON", "0 * * * * *"))) {
            assertThat(cronTimes(context)).containsExactly("0 * * * * *");
        }
    }

    /** Runs every second. The first run throws, and the next one must still come. */
    @Test
    void anErrorDoesNotStopTheNextRun() {
        when(overdueTicketService.escalateOverdueTickets()).thenThrow(new IllegalStateException("test error")).thenReturn(0);

        try (AnnotationConfigApplicationContext context = start(Map.of("SLA_CHECK_CRON", "* * * * * *"))) {
            verify(overdueTicketService, timeout(10_000).atLeast(2)).escalateOverdueTickets();
        }
    }

    /** Replaces the real environment variables, so the test does not depend on the computer. */
    private AnnotationConfigApplicationContext start(Map<String, Object> environmentVariables) {
        String name = StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME;
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources()
                .replace(name, new SystemEnvironmentPropertySource(name, environmentVariables));
        context.registerBean(OverdueTicketService.class, () -> overdueTicketService);
        context.register(SchedulingConfig.class, ContractExpirationChecker.class, OverdueTicketChecker.class);
        context.refresh();
        return context;
    }

    private static List<String> cronTimes(AnnotationConfigApplicationContext context) {
        return context.getBean(ScheduledAnnotationBeanPostProcessor.class).getScheduledTasks().stream()
                .map(ScheduledTask::getTask)
                .map(task -> ((CronTask) task).getExpression())
                .toList();
    }
}
