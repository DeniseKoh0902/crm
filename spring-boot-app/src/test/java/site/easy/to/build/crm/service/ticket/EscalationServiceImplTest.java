package site.easy.to.build.crm.service.ticket;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.TicketSla;
import site.easy.to.build.crm.entity.TicketStatusHistory;
import site.easy.to.build.crm.repository.TicketRepository;
import site.easy.to.build.crm.repository.TicketSlaRepository;
import site.easy.to.build.crm.repository.TicketStatusHistoryRepository;
import site.easy.to.build.crm.service.ticket.EscalationService.EscalatedTicket;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Unit tests for Module 3, UC-13: the overdue rules and escalating one ticket (no database needed). */
class EscalationServiceImplTest {

    /** The clock always shows this time. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 15, 10, 0);
    private static final LocalDateTime MISSED = NOW.minusHours(1);

    private TicketRepository ticketRepository;
    private TicketSlaRepository slaRepository;
    private TicketStatusHistoryRepository historyRepository;
    private EscalationServiceImpl service;

    @BeforeEach
    void setUp() {
        ticketRepository = mock(TicketRepository.class);
        slaRepository = mock(TicketSlaRepository.class);
        historyRepository = mock(TicketStatusHistoryRepository.class);
        Clock clock = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        service = new EscalationServiceImpl(ticketRepository, slaRepository, historyRepository, clock);
    }

    @ParameterizedTest
    @ValueSource(strings = {"open", "assigned", "in-progress", "on-hold", "reopened", "pending-customer-response"})
    void unfinishedOverdueTicketIsEscalatedWithOneHistoryRow(String status) {
        Ticket ticket = ticket(status);
        deadline(MISSED);

        EscalatedTicket result = service.escalateIfOverdue(1);

        assertThat(result.ticket()).isSameAs(ticket);
        assertThat(result.deadline()).isEqualTo(MISSED);
        assertThat(ticket.getStatus()).isEqualTo("escalated");
        verify(ticketRepository, times(1)).save(ticket);
        ArgumentCaptor<TicketStatusHistory> saved = ArgumentCaptor.forClass(TicketStatusHistory.class);
        verify(historyRepository, times(1)).save(saved.capture());
        TicketStatusHistory entry = saved.getValue();
        assertThat(entry.getTicketId()).isEqualTo(1);
        assertThat(entry.getOldStatus()).isEqualTo(status);
        assertThat(entry.getNewStatus()).isEqualTo("escalated");
        assertThat(entry.getChangedBy()).isEqualTo("System");
        assertThat(entry.getNote()).isEqualTo("SLA deadline passed");
        assertThat(entry.getCreatedAt()).isEqualTo(NOW);
    }

    /** Also the case where staff resolved the ticket just before the lock. */
    @ParameterizedTest
    @ValueSource(strings = {"resolved", "closed", "archived", "escalated"})
    void finishedOrEscalatedTicketIsSkipped(String status) {
        ticket(status);
        deadline(MISSED);

        assertSkipped();
    }

    @Test
    void ticketWithoutDeadlineIsSkipped() {
        ticket("open");

        assertSkipped();
    }

    @Test
    void deadlineExactlyNowIsNotOverdue() {
        ticket("open");
        deadline(NOW);

        assertSkipped();
    }

    @Test
    void deadlineOneSecondAgoIsOverdue() {
        ticket("open");
        deadline(NOW.minusSeconds(1));

        assertThat(service.escalateIfOverdue(1)).isNotNull();
    }

    /** Staff gave the ticket more time just before the lock. */
    @Test
    void ticketWithANewFutureDeadlineIsSkipped() {
        ticket("open");
        deadline(NOW.plusHours(4));

        assertSkipped();
    }

    @Test
    void ticketAlreadyEscalatedForThisDeadlineIsSkipped() {
        ticket("in-progress");
        deadline(MISSED);
        escalatedForDeadline(MISSED);

        assertSkipped();
    }

    @Test
    void newMissedDeadlineIsEscalatedAgain() {
        ticket("in-progress");
        escalatedForDeadline(NOW.minusDays(2));     // the old deadline
        deadline(MISSED);                           // the new one

        assertThat(service.escalateIfOverdue(1)).isNotNull();
    }

    @Test
    void deletedTicketIsSkipped() {
        deadline(MISSED);

        assertSkipped();
    }

    @Test
    void ticketIsLockedBeforeTheDeadlineAndHistoryAreRead() {
        ticket("open");
        deadline(MISSED);

        service.escalateIfOverdue(1);

        InOrder order = inOrder(ticketRepository, slaRepository, historyRepository);
        order.verify(ticketRepository).findAndLockByTicketId(1);
        order.verify(slaRepository).findById(1);
        order.verify(historyRepository).existsByTicketIdAndChangedByAndNewStatusAndCreatedAtGreaterThanEqual(
                1, "System", "escalated", MISSED);
    }

    /** The error must leave the method, otherwise @Transactional would not roll the status back. */
    @Test
    void historyFailureIsNotSwallowed() {
        ticket("open");
        deadline(MISSED);
        when(historyRepository.save(any())).thenThrow(new IllegalStateException("database error"));

        assertThatThrownBy(() -> service.escalateIfOverdue(1)).isInstanceOf(IllegalStateException.class);
    }

    private Ticket ticket(String status) {
        Ticket ticket = new Ticket("Printer", "Broken", status, "high", null, null, null, NOW.minusDays(3));
        ticket.setTicketId(1);
        when(ticketRepository.findAndLockByTicketId(1)).thenReturn(ticket);
        return ticket;
    }

    private void deadline(LocalDateTime deadline) {
        when(slaRepository.findById(1)).thenReturn(Optional.of(new TicketSla(1, deadline)));
    }

    private void escalatedForDeadline(LocalDateTime deadline) {
        when(historyRepository.existsByTicketIdAndChangedByAndNewStatusAndCreatedAtGreaterThanEqual(
                1, "System", "escalated", deadline)).thenReturn(true);
    }

    private void assertSkipped() {
        assertThat(service.escalateIfOverdue(1)).isNull();
        verify(ticketRepository, never()).save(any());
        verify(historyRepository, never()).save(any());
    }
}
