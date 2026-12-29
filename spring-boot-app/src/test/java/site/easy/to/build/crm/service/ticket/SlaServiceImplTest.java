package site.easy.to.build.crm.service.ticket;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import site.easy.to.build.crm.entity.SlaSetting;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.TicketSla;
import site.easy.to.build.crm.entity.TicketStatusHistory;
import site.easy.to.build.crm.repository.SlaSettingRepository;
import site.easy.to.build.crm.repository.TicketRepository;
import site.easy.to.build.crm.repository.TicketSlaRepository;
import site.easy.to.build.crm.repository.TicketStatusHistoryRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Unit tests for Module 3, UC-12 Set SLA Deadline (no database needed). */
class SlaServiceImplTest {

    /** The clock always shows this time. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 15, 10, 0);
    private static final LocalDateTime CREATED = LocalDateTime.of(2026, 1, 14, 9, 30);

    private TicketSlaRepository slaRepository;
    private SlaSettingRepository settingRepository;
    private TicketRepository ticketRepository;
    private TicketStatusHistoryRepository historyRepository;
    private SlaServiceImpl service;

    @BeforeEach
    void setUp() {
        slaRepository = mock(TicketSlaRepository.class);
        settingRepository = mock(SlaSettingRepository.class);
        ticketRepository = mock(TicketRepository.class);
        historyRepository = mock(TicketStatusHistoryRepository.class);
        hours("critical", 4);
        hours("urgent", 8);
        hours("high", 24);
        hours("medium", 48);
        hours("low", 72);

        Clock clock = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        service = new SlaServiceImpl(slaRepository, settingRepository, ticketRepository, historyRepository, clock);
    }

    // New ticket

    @ParameterizedTest
    @CsvSource({"critical,4", "urgent,8", "high,24", "medium,48", "low,72"})
    void newTicketGetsCreatedTimePlusHours(String priority, int hours) {
        service.setDeadlineForNewTicket(ticket("open", priority));

        assertThat(savedDeadline()).isEqualTo(CREATED.plusHours(hours));
    }

    @Test
    void changedHoursAreUsedForTheNextTicket() {
        hours("high", 10);

        service.setDeadlineForNewTicket(ticket("open", "high"));

        assertThat(savedDeadline()).isEqualTo(CREATED.plusHours(10));
    }

    @ParameterizedTest
    @ValueSource(strings = {"resolved", "closed", "archived"})
    void finishedTicketsGetNoNewDeadline(String status) {
        service.setDeadlineForNewTicket(ticket(status, "high"));
        service.updateDeadlineAfterPriorityChange(ticket(status, "high"), "low");

        verifyDeadlineNotTouched();
    }

    @Test
    void priorityClosedGetsNoDeadline() {
        service.setDeadlineForNewTicket(ticket("open", "closed"));

        verify(slaRepository, never()).save(any());
    }

    // Priority change

    @Test
    void priorityChangeRecalculatesFromNow() {
        service.updateDeadlineAfterPriorityChange(ticket("open", "critical"), "low");

        assertThat(savedDeadline()).isEqualTo(NOW.plusHours(4));
    }

    @Test
    void savingWithoutPriorityChangeKeepsTheDeadline() {
        service.updateDeadlineAfterPriorityChange(ticket("open", "high"), "high");

        verifyDeadlineNotTouched();
    }

    @Test
    void changeToPriorityClosedRemovesTheDeadline() {
        service.updateDeadlineAfterPriorityChange(ticket("open", "closed"), "high");

        verify(slaRepository).deleteById(1);
        verify(slaRepository, never()).save(any());
    }

    // Status change

    @Test
    void reopenedTicketGetsANewDeadlineFromNow() {
        service.updateDeadlineAfterStatusChange(ticket("reopened", "urgent"), "reopened");

        assertThat(savedDeadline()).isEqualTo(NOW.plusHours(8));
    }

    @Test
    void reopenedTicketWithPriorityClosedGetsNoDeadline() {
        service.updateDeadlineAfterStatusChange(ticket("reopened", "closed"), "reopened");

        verify(slaRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"open", "assigned", "in-progress", "on-hold", "pending-customer-response",
            "escalated", "resolved", "closed", "archived"})
    void otherStatusChangesKeepTheDeadline(String newStatus) {
        service.updateDeadlineAfterStatusChange(ticket(newStatus, "high"), newStatus);

        verifyDeadlineNotTouched();
    }

    // Deadline set by hand

    @Test
    void futureDeadlineIsSavedWithOneHistoryRow() {
        stored(ticket("in-progress", "high"));
        deadline(LocalDateTime.of(2026, 1, 15, 12, 0));

        service.changeDeadline(1, "2026-01-16T09:15", "manager");

        assertThat(savedDeadline()).isEqualTo(LocalDateTime.of(2026, 1, 16, 9, 15));
        TicketStatusHistory entry = savedEntry();
        assertThat(entry.getTicketId()).isEqualTo(1);
        assertThat(entry.getOldStatus()).isEqualTo("in-progress");
        assertThat(entry.getNewStatus()).isEqualTo("in-progress");
        assertThat(entry.getChangedBy()).isEqualTo("manager");
        assertThat(entry.getNote()).isEqualTo("SLA deadline changed from 2026-01-15 12:00 to 2026-01-16 09:15");
        assertThat(entry.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void firstDeadlineIsRecordedAsChangedFromNone() {
        stored(ticket("open", "closed"));

        service.changeDeadline(1, "2026-01-16T09:15", "manager");

        assertThat(savedEntry().getNote()).isEqualTo("SLA deadline changed from none to 2026-01-16 09:15");
    }

    /** The second value is exactly now, which is not in the future. */
    @ParameterizedTest
    @ValueSource(strings = {"2026-01-15T09:59", "2026-01-15T10:00"})
    void pastDeadlineIsRejected(String deadline) {
        stored(ticket("open", "high"));

        assertRejected(deadline, "The deadline must be in the future.");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  ", "tomorrow", "2026-02-30T10:00"})
    void emptyOrUnreadableDeadlineIsRejected(String deadline) {
        stored(ticket("open", "high"));

        assertRejected(deadline, "Please choose a date and time.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"resolved", "closed", "archived"})
    void deadlineOfFinishedTicketCannotBeChanged(String status) {
        stored(ticket(status, "high"));

        assertRejected("2026-01-16T09:15", "The deadline of a finished ticket cannot be changed.");
    }

    /** The error must leave the method, otherwise @Transactional would not roll the deadline back. */
    @Test
    void historyFailureIsNotSwallowed() {
        stored(ticket("open", "high"));
        when(historyRepository.save(any())).thenThrow(new IllegalStateException("database error"));

        assertThatThrownBy(() -> service.changeDeadline(1, "2026-01-16T09:15", "manager"))
                .isInstanceOf(IllegalStateException.class);
    }

    // SLA hours

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "721", "abc", "", "1.5", "-5"})
    void wrongHoursAreRejectedAndNothingIsSaved(String wrong) {
        Map<String, String> form = form();
        form.put("low", wrong);     // the last one, so the others were already checked

        assertThatThrownBy(() -> service.saveHours(form))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("SLA hours must be a whole number from 1 to 720.");
        verify(settingRepository, never()).save(any());
        verify(settingRepository, never()).saveAll(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void hours1And720AreAccepted() {
        Map<String, String> form = form();
        form.put("critical", "1");
        form.put("low", "720");

        service.saveHours(form);

        ArgumentCaptor<List<SlaSetting>> saved = ArgumentCaptor.forClass(List.class);
        verify(settingRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(SlaSetting::getPriority)
                .containsExactly("critical", "urgent", "high", "medium", "low");
        assertThat(saved.getValue()).extracting(SlaSetting::getHours).containsExactly(1, 8, 24, 48, 720);
    }

    // Text on the pages

    @Test
    void unfinishedTicketShowsDueInOrOverdueBy() {
        deadline(NOW.plusHours(5).plusMinutes(20));
        assertThat(service.getDeadlineText(ticket("open", "high"))).isEqualTo("2026-01-15 15:20 (Due in 5 h 20 min)");

        deadline(NOW.minusHours(2).minusMinutes(5));
        assertThat(service.getDeadlineText(ticket("open", "high"))).isEqualTo("2026-01-15 07:55 (Overdue by 2 h 5 min)");

        deadline(NOW.plusHours(72));
        assertThat(service.getDeadlineText(ticket("open", "low"))).isEqualTo("2026-01-18 10:00 (Due in 72 h 0 min)");
    }

    @Test
    void finishedTicketShowsOnlyTheDeadline() {
        deadline(NOW.minusHours(2));

        assertThat(service.getDeadlineText(ticket("closed", "high"))).isEqualTo("2026-01-15 08:00");
    }

    @Test
    void ticketWithoutDeadlineShowsNoDeadline() {
        assertThat(service.getDeadlineText(ticket("open", "closed"))).isEqualTo("No deadline");
    }

    @Test
    void listLoadsAllDeadlinesInOneQuery() {
        Ticket first = ticket("open", "high");
        Ticket second = ticket("open", "closed");
        second.setTicketId(2);
        when(slaRepository.findAllById(List.of(1, 2))).thenReturn(List.of(new TicketSla(1, NOW.plusHours(1))));

        Map<Integer, String> texts = service.getDeadlineTexts(List.of(first, second));

        assertThat(texts).containsEntry(1, "2026-01-15 11:00 (Due in 1 h 0 min)").containsEntry(2, "No deadline");
        verify(slaRepository, times(1)).findAllById(any());
        verify(slaRepository, never()).findById(any());
    }

    private void hours(String priority, int hours) {
        when(settingRepository.findById(priority)).thenReturn(Optional.of(new SlaSetting(priority, hours)));
    }

    private Ticket ticket(String status, String priority) {
        Ticket ticket = new Ticket("Printer", "Broken", status, priority, null, null, null, CREATED);
        ticket.setTicketId(1);
        return ticket;
    }

    private void stored(Ticket ticket) {
        when(ticketRepository.findByTicketId(1)).thenReturn(ticket);
    }

    private void deadline(LocalDateTime deadline) {
        when(slaRepository.findById(1)).thenReturn(Optional.of(new TicketSla(1, deadline)));
    }

    private Map<String, String> form() {
        return new HashMap<>(Map.of("critical", "4", "urgent", "8", "high", "24", "medium", "48", "low", "72"));
    }

    private LocalDateTime savedDeadline() {
        ArgumentCaptor<TicketSla> saved = ArgumentCaptor.forClass(TicketSla.class);
        verify(slaRepository, times(1)).save(saved.capture());
        assertThat(saved.getValue().getTicketId()).isEqualTo(1);
        return saved.getValue().getDeadline();
    }

    private TicketStatusHistory savedEntry() {
        ArgumentCaptor<TicketStatusHistory> saved = ArgumentCaptor.forClass(TicketStatusHistory.class);
        verify(historyRepository, times(1)).save(saved.capture());
        return saved.getValue();
    }

    private void assertRejected(String deadline, String message) {
        assertThatThrownBy(() -> service.changeDeadline(1, deadline, "manager"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(message);
        verifyDeadlineNotTouched();
        verify(historyRepository, never()).save(any());
    }

    private void verifyDeadlineNotTouched() {
        verify(slaRepository, never()).save(any());
        verify(slaRepository, never()).deleteById(any());
    }
}
