package site.easy.to.build.crm.service.ticket;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.TicketStatusHistory;
import site.easy.to.build.crm.repository.TicketRepository;
import site.easy.to.build.crm.repository.TicketStatusHistoryRepository;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/** Unit tests for Module 3, UC-11 and UC-11.1 (no database needed). */
class TicketStatusServiceImplTest {

    private static final List<String> STATUSES = List.of("open", "assigned", "in-progress", "on-hold",
            "pending-customer-response", "escalated", "resolved", "reopened", "closed", "archived");

    /** Every allowed change, written out separately from the service so that a wrong rule is found. */
    private static final Set<String> ALLOWED = Set.of(
            "open>assigned", "open>in-progress", "open>on-hold", "open>escalated", "open>closed",
            "assigned>in-progress", "assigned>on-hold", "assigned>escalated",
            "in-progress>on-hold", "in-progress>pending-customer-response", "in-progress>resolved", "in-progress>escalated",
            "on-hold>in-progress", "on-hold>escalated",
            "pending-customer-response>in-progress", "pending-customer-response>resolved", "pending-customer-response>closed",
            "escalated>in-progress", "escalated>resolved",
            "resolved>closed", "resolved>reopened",
            "reopened>assigned", "reopened>in-progress", "reopened>escalated",
            "closed>reopened", "closed>archived");

    private TicketRepository ticketRepository;
    private TicketStatusHistoryRepository historyRepository;
    private EntityManager entityManager;
    private TicketStatusServiceImpl service;

    @BeforeEach
    void setUp() {
        ticketRepository = mock(TicketRepository.class);
        historyRepository = mock(TicketStatusHistoryRepository.class);
        entityManager = mock(EntityManager.class);
        service = new TicketStatusServiceImpl(ticketRepository, historyRepository, entityManager);
    }

    static Stream<String> allowedChanges() {
        return ALLOWED.stream().sorted();
    }

    /** All 100 pairs minus the allowed ones, including same status to same status. */
    static Stream<String> rejectedChanges() {
        return STATUSES.stream()
                .flatMap(from -> STATUSES.stream().map(to -> from + ">" + to))
                .filter(pair -> !ALLOWED.contains(pair));
    }

    @ParameterizedTest
    @MethodSource("allowedChanges")
    void allowedChangeSavesStatusAndOneHistoryEntry(String pair) {
        String from = pair.split(">")[0];
        String to = pair.split(">")[1];
        Ticket ticket = ticketWithStatus(from);

        service.changeStatus(1, to, "shahir", "  Called customer  ");

        assertThat(ticket.getStatus()).isEqualTo(to);
        verify(ticketRepository, times(1)).save(ticket);
        TicketStatusHistory entry = savedEntry();
        assertThat(entry.getTicketId()).isEqualTo(1);
        assertThat(entry.getOldStatus()).isEqualTo(from);
        assertThat(entry.getNewStatus()).isEqualTo(to);
        assertThat(entry.getChangedBy()).isEqualTo("shahir");
        assertThat(entry.getNote()).isEqualTo("Called customer");
        assertThat(entry.getCreatedAt()).isNotNull();
    }

    @ParameterizedTest
    @MethodSource("rejectedChanges")
    void otherChangeIsRejectedAndSavesNothing(String pair) {
        String from = pair.split(">")[0];
        String to = pair.split(">")[1];
        Ticket ticket = ticketWithStatus(from);

        assertThatThrownBy(() -> service.changeStatus(1, to, "shahir", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A ticket cannot change from " + from + " to " + to + ".");
        assertThat(ticket.getStatus()).isEqualTo(from);
        verifyNothingSaved();
    }

    @Test
    void closedToInProgressIsRejectedWithClearMessage() {
        ticketWithStatus("closed");

        assertThatThrownBy(() -> service.changeStatus(1, "in-progress", "shahir", null))
                .hasMessage("A ticket cannot change from closed to in-progress.");
        verifyNothingSaved();
    }

    @Test
    void archivedHasNoNextStatus() {
        assertThat(service.getAllowedNextStatuses("archived")).isEmpty();
    }

    @Test
    void missingOrUnknownNewStatusIsRejected() {
        ticketWithStatus("open");

        assertThatThrownBy(() -> service.changeStatus(1, null, "shahir", null))
                .hasMessage("Please select a new status.");
        assertThatThrownBy(() -> service.changeStatus(1, "banana", "shahir", null))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNothingSaved();
    }

    @Test
    void systemWorksAsChangedBy() {
        ticketWithStatus("open");

        service.changeStatus(1, "escalated", "System", null);

        assertThat(savedEntry().getChangedBy()).isEqualTo("System");
    }

    @Test
    void noteOver500CharactersIsRejected() {
        ticketWithStatus("open");

        assertThatThrownBy(() -> service.changeStatus(1, "assigned", "shahir", "x".repeat(501)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The note cannot be longer than 500 characters.");
        verifyNothingSaved();
    }

    @Test
    void noteOf500CharactersAfterTrimmingIsAccepted() {
        ticketWithStatus("open");

        service.changeStatus(1, "assigned", "shahir", "  " + "x".repeat(500) + "  ");

        assertThat(savedEntry().getNote()).hasSize(500);
    }

    @Test
    void blankNoteIsSavedAsNull() {
        ticketWithStatus("open");

        service.changeStatus(1, "assigned", "shahir", "   ");

        assertThat(savedEntry().getNote()).isNull();
    }

    @Test
    void unknownTicketIsRejected() {
        when(ticketRepository.findAndLockByTicketId(anyInt())).thenReturn(null);

        assertThatThrownBy(() -> service.changeStatus(99, "assigned", "shahir", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Ticket not found.");
        verifyNothingSaved();
    }

    /** The page loaded "in-progress", but the scheduler escalated the ticket before staff got the lock. */
    @Test
    void statusReadAfterTheLockIsUsedNotTheOldOne() {
        Ticket ticket = ticketWithStatus("in-progress");
        doAnswer(call -> {
            ticket.setStatus("escalated");
            return null;
        }).when(entityManager).refresh(ticket);

        // Allowed from in-progress, but not from escalated
        assertThatThrownBy(() -> service.changeStatus(1, "on-hold", "shahir", null))
                .hasMessage("A ticket cannot change from escalated to on-hold.");
        verifyNothingSaved();

        // Allowed from both, and the history shows the real old status
        service.changeStatus(1, "resolved", "shahir", null);
        assertThat(savedEntry().getOldStatus()).isEqualTo("escalated");

        InOrder order = inOrder(ticketRepository, entityManager);
        order.verify(ticketRepository).findAndLockByTicketId(1);
        order.verify(entityManager).refresh(ticket);
    }

    /** Only the scheduler may do this (UC-13). */
    @Test
    void staffCannotEscalateWhileWaitingForTheCustomer() {
        ticketWithStatus("pending-customer-response");

        assertThatThrownBy(() -> service.changeStatus(1, "escalated", "shahir", null))
                .hasMessage("A ticket cannot change from pending-customer-response to escalated.");
        verifyNothingSaved();
    }

    /** The error must leave the method, otherwise @Transactional would not roll the status back. */
    @Test
    void historyFailureIsNotSwallowed() {
        ticketWithStatus("open");
        when(historyRepository.save(any())).thenThrow(new IllegalStateException("database error"));

        assertThatThrownBy(() -> service.changeStatus(1, "assigned", "shahir", null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void historyComesFromTheNewestFirstQuery() {
        List<TicketStatusHistory> rows = List.of(new TicketStatusHistory());
        when(historyRepository.findByTicketIdOrderByCreatedAtDescIdDesc(1)).thenReturn(rows);

        assertThat(service.getHistory(1)).isSameAs(rows);
    }

    private Ticket ticketWithStatus(String status) {
        Ticket ticket = new Ticket();
        ticket.setTicketId(1);
        ticket.setStatus(status);
        when(ticketRepository.findAndLockByTicketId(1)).thenReturn(ticket);
        return ticket;
    }

    private TicketStatusHistory savedEntry() {
        ArgumentCaptor<TicketStatusHistory> saved = ArgumentCaptor.forClass(TicketStatusHistory.class);
        verify(historyRepository, times(1)).save(saved.capture());
        return saved.getValue();
    }

    private void verifyNothingSaved() {
        verify(ticketRepository, never()).save(any());
        verify(historyRepository, never()).save(any());
    }
}
