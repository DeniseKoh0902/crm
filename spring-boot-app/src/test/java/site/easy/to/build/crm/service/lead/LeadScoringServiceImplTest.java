package site.easy.to.build.crm.service.lead;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;
import org.springframework.data.domain.PageRequest;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.repository.LeadActionRepository;
import site.easy.to.build.crm.repository.LeadRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/** Unit tests for Module 2, UC-7 Score Leads (no database needed). */
class LeadScoringServiceImplTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 6, 15, 12, 0);

    private LeadRepository leadRepository;
    private LeadActionRepository leadActionRepository;
    private LeadScoringServiceImpl service;
    private Lead lead;
    private Customer customer;

    // This lead has no points: other status, no phone, no email and no action
    @BeforeEach
    void setUp() {
        leadRepository = mock(LeadRepository.class);
        leadActionRepository = mock(LeadActionRepository.class);
        service = new LeadScoringServiceImpl(leadRepository, leadActionRepository,
                Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC));

        customer = new Customer();
        lead = lead(10);
        lead.setStatus("archived");
        lead.setCustomer(customer);
        when(leadRepository.findByLeadId(10)).thenReturn(lead);
    }

    // Step 2: status

    @ParameterizedTest
    @CsvSource(value = {"scheduled, 40", "Scheduled, 40", "meeting-to-schedule, 30", "assign-to-sales, 20",
            "archived, 0", "success, 0", "something-else, 0", "'', 0", "NULL, 0"}, nullValues = "NULL")
    void statusPoints(String status, int points) {
        lead.setStatus(status);

        assertThat(service.calculateScore(10)).isEqualTo(points);
    }

    // Step 3: contact details

    @ParameterizedTest
    @CsvSource(value = {"0123, NULL, 15", "NULL, 0456, 15", "0123, 0456, 15", "NULL, NULL, 0", "'', '  ', 0"}, nullValues = "NULL")
    void phoneOfLeadOrCustomerCountsOnce(String leadPhone, String customerPhone, int points) {
        lead.setPhone(leadPhone);
        customer.setPhone(customerPhone);

        assertThat(service.calculateScore(10)).isEqualTo(points);
    }

    @ParameterizedTest
    @CsvSource(value = {"a@b.com, 15", "NULL, 0", "'', 0", "'  ', 0"}, nullValues = "NULL")
    void onlyTheCustomerEmailCounts(String email, int points) {
        customer.setEmail(email);

        assertThat(service.calculateScore(10)).isEqualTo(points);
    }

    // Step 4: latest action

    @ParameterizedTest
    @CsvSource({"0, 30", "7, 30", "8, 20", "30, 20", "31, 10", "90, 10", "91, 0", "-1, 0"})
    void activityPointsByCalendarDays(int daysAgo, int points) {
        LocalDateTime day = NOW.minusDays(daysAgo);

        latestActionAt(day.toLocalDate().atStartOfDay());
        assertThat(service.calculateScore(10)).isEqualTo(points);

        latestActionAt(day.toLocalDate().atTime(23, 59, 59));
        assertThat(service.calculateScore(10)).isEqualTo(points);
    }

    // Step 5: total

    @Test
    void highestScoreIs100AndIsSavedWithTheTime() {
        lead.setStatus("scheduled");
        lead.setPhone("0123");
        customer.setPhone("0456");
        customer.setEmail("a@b.com");
        latestActionAt(NOW);

        assertThat(service.calculateScore(10)).isEqualTo(100);

        verify(leadRepository).updateScore(10, 100, NOW);
        assertThat(lead.getLeadScore()).isEqualTo(100);
        assertThat(lead.getScoreUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    void missingDataScoresZero() {
        lead.setStatus(null);
        lead.setCustomer(null);
        lead.setLeadScore(50);

        assertThat(service.calculateScore(10)).isZero();
        verify(leadRepository).updateScore(10, 0, NOW);
        assertThat(lead.getLeadScore()).isZero();
    }

    @Test
    void unknownLeadIsRefused() {
        assertThatThrownBy(() -> service.calculateScore(99)).isInstanceOf(NoSuchElementException.class);
        verify(leadRepository, never()).updateScore(anyInt(), anyInt(), any());
    }

    // Unsaved changes must be written before they are read

    @Test
    void unsavedChangesAreWrittenFirst() {
        service.calculateScore(10);

        InOrder order = inOrder(leadRepository, leadActionRepository);
        order.verify(leadRepository).flush();
        order.verify(leadRepository).findByLeadId(10);
        order.verify(leadActionRepository).findLatestActionTime(10);
        order.verify(leadRepository).updateScore(10, 0, NOW);
    }

    // Customer change and full refresh

    @Test
    void customerRecalculationUpdatesAllLeadsOfTheCustomer() {
        when(leadRepository.findByCustomerCustomerId(5)).thenReturn(List.of(lead, lead(11)));

        service.recalculateForCustomer(5);

        InOrder order = inOrder(leadRepository);
        order.verify(leadRepository).flush();
        order.verify(leadRepository).findByCustomerCustomerId(5);
        order.verify(leadRepository).updateScore(10, 0, NOW);
        order.verify(leadRepository).updateScore(11, 0, NOW);
    }

    @Test
    void refreshLocksAndUpdates100LeadsAtATime() {
        when(leadRepository.findBatchForUpdate(7, PageRequest.of(0, 100))).thenReturn(List.of(lead, lead(12)));

        assertThat(service.refreshBatch(7)).isEqualTo(12);
        verify(leadRepository).updateScore(10, 0, NOW);
        verify(leadRepository).updateScore(12, 0, NOW);
        verify(leadRepository, never()).save(any());
    }

    @Test
    void refreshReturnsZeroWhenNoLeadsAreLeft() {
        when(leadRepository.findBatchForUpdate(12, PageRequest.of(0, 100))).thenReturn(List.of());

        assertThat(service.refreshBatch(12)).isZero();
    }

    private Lead lead(int id) {
        Lead newLead = new Lead();
        newLead.setLeadId(id);
        return newLead;
    }

    private void latestActionAt(LocalDateTime time) {
        when(leadActionRepository.findLatestActionTime(10)).thenReturn(time);
    }
}
