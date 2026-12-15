package site.easy.to.build.crm.service.lead.scoring;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.repository.LeadActionRepository;
import site.easy.to.build.crm.repository.LeadRepository;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeadScoringServiceImplTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 15, 12, 0);

    @Mock private LeadRepository leadRepository;
    @Mock private LeadActionRepository leadActionRepository;
    @Mock private EntityManager entityManager;

    private LeadScoringServiceImpl scoringService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(ZoneId.of("Asia/Kuala_Lumpur")).toInstant(),
                ZoneId.of("Asia/Kuala_Lumpur"));
        scoringService = new LeadScoringServiceImpl(leadRepository, leadActionRepository, clock, entityManager);
    }

    @Test
    void nullLeadAlwaysScoresZeroEvenWhenRecentActivityExists() {
        assertEquals(0, scoringService.calculateScore(null, NOW.minusDays(1), NOW));
    }

    @ParameterizedTest
    @CsvSource({
            "scheduled, 40",
            "meeting-to-schedule, 30",
            "assign-to-sales, 20",
            "success, 0",
            "archived, 0",
            "unknown-status, 0"
    })
    void statusUsesApprovedPoints(String status, int expected) {
        Lead lead = new Lead();
        lead.setStatus(status);

        assertEquals(expected, scoringService.calculateScore(lead, null, NOW));
    }

    @Test
    void missingStatusReceivesNoStatusPoints() {
        Lead lead = new Lead();
        assertEquals(0, scoringService.calculateScore(lead, null, NOW));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void missingOrBlankStatusReceivesNoStatusPoints(String status) {
        Lead lead = new Lead();
        lead.setStatus(status);
        assertEquals(0, scoringService.calculateScore(lead, null, NOW));
    }

    @Test
    void leadPhoneAwardsOnePhoneFactor() {
        Lead lead = new Lead();
        lead.setPhone(" 0123456789 ");
        Customer customer = new Customer();
        customer.setPhone("0199999999");
        lead.setCustomer(customer);

        assertEquals(LeadScoringPolicy.PHONE_POINTS, scoringService.calculateScore(lead, null, NOW));
    }

    @Test
    void customerPhoneAwardsPhoneFactorWhenLeadPhoneMissing() {
        Lead lead = new Lead();
        Customer customer = new Customer();
        customer.setPhone("0199999999");
        lead.setCustomer(customer);

        assertEquals(LeadScoringPolicy.PHONE_POINTS, scoringService.calculateScore(lead, null, NOW));
    }

    @Test
    void customerEmailAwardsEmailFactor() {
        Lead lead = new Lead();
        Customer customer = new Customer();
        customer.setEmail("customer@example.test");
        lead.setCustomer(customer);

        assertEquals(LeadScoringPolicy.CUSTOMER_EMAIL_POINTS, scoringService.calculateScore(lead, null, NOW));
    }

    @Test
    void missingContactInformationAwardsNoContactPoints() {
        Lead lead = new Lead();
        lead.setPhone("  ");
        Customer customer = new Customer();
        customer.setPhone(null);
        customer.setEmail(" ");
        lead.setCustomer(customer);

        assertEquals(0, scoringService.calculateScore(lead, null, NOW));
    }

    @ParameterizedTest
    @CsvSource({
            "7, 30",
            "8, 20",
            "30, 20",
            "31, 10",
            "90, 10",
            "91, 0"
    })
    void onlyLatestActionAgeWindowAwardsActivityPoints(int daysAgo, int expected) {
        LocalDateTime latestActionAt = NOW.minusDays(daysAgo);
        assertEquals(expected, scoringService.calculateScore(new Lead(), latestActionAt, NOW));
    }

    @Test
    void noActionOrNullActionTimestampAwardsNoActivityPoints() {
        assertEquals(0, scoringService.calculateScore(new Lead(), null, NOW));
    }

    @Test
    void futureActionTimestampDoesNotAwardActivityPoints() {
        assertEquals(0, scoringService.calculateScore(new Lead(), NOW.plusMinutes(1), NOW));
    }

    @Test
    void maximumScoreIsOneHundredAndPhoneNeverStacks() {
        Lead lead = new Lead();
        lead.setStatus("scheduled");
        lead.setPhone("0123456789");
        Customer customer = new Customer();
        customer.setPhone("0199999999");
        customer.setEmail("customer@example.test");
        lead.setCustomer(customer);

        int score = scoringService.calculateScore(lead, NOW.minusDays(1), NOW);

        assertEquals(100, score);
        assertEquals(LeadScoringPolicy.MAX_SCORE, score);
    }

    @Test
    void recalculationPersistsScoreAndUpdatedTimestampUsingLatestTimestampQuery() {
        Lead lead = new Lead();
        lead.setLeadId(42);
        lead.setStatus("assign-to-sales");
        lead.setPhone("0123456789");
        Customer customer = new Customer();
        customer.setEmail("customer@example.test");
        lead.setCustomer(customer);
        when(leadRepository.findByLeadId(42)).thenReturn(lead);
        when(leadActionRepository.findMostRecentTimestampByLeadId(42)).thenReturn(NOW.minusDays(8));

        scoringService.recalculateLead(42);

        assertEquals(70, lead.getLeadScore());
        assertEquals(NOW, lead.getScoreUpdatedAt());
        verify(leadActionRepository).findMostRecentTimestampByLeadId(42);
        verify(leadRepository).save(lead);
    }

    @Test
    void multipleActionsUseOnlyTheMostRecentNonNullTimestamp() {
        Lead lead = new Lead();
        lead.setLeadId(44);
        lead.setStatus("success");
        when(leadRepository.findByLeadId(44)).thenReturn(lead);
        // The repository MAX query returns the latest timestamp across these
        // actions; older timestamps and null timestamps do not add points.
        when(leadActionRepository.findMostRecentTimestampByLeadId(44)).thenReturn(NOW.minusDays(31));

        scoringService.recalculateLead(44);

        assertEquals(LeadScoringPolicy.ACTIVITY_31_TO_90_DAYS_POINTS, lead.getLeadScore());
        verify(leadActionRepository).findMostRecentTimestampByLeadId(44);
    }

    @Test
    void refreshAllScoresProcessesEveryPageWithBoundedBatchRequests() {
        Lead first = lead(1);
        Lead second = lead(2);
        when(leadRepository.findAll(any(Pageable.class))).thenAnswer(invocation -> {
            Pageable pageable = invocation.getArgument(0);
            List<Lead> content = pageable.getPageNumber() == 0 ? List.of(first) : List.of(second);
            return new PageImpl<>(content, pageable, 101);
        });
        when(leadActionRepository.findMostRecentTimestampByLeadId(1)).thenReturn(null);
        when(leadActionRepository.findMostRecentTimestampByLeadId(2)).thenReturn(null);

        assertEquals(2, scoringService.refreshAllScores());

        ArgumentCaptor<Pageable> pages = ArgumentCaptor.forClass(Pageable.class);
        verify(leadRepository, times(2)).findAll(pages.capture());
        assertEquals(100, pages.getAllValues().get(0).getPageSize());
        assertEquals(0, pages.getAllValues().get(0).getPageNumber());
        assertEquals(1, pages.getAllValues().get(1).getPageNumber());
        verify(leadRepository).save(first);
        verify(leadRepository).save(second);
    }

    @Test
    void customerContactRefreshUsesPagedLeadQuery() {
        Lead lead = lead(9);
        when(leadRepository.findByCustomerCustomerId(org.mockito.ArgumentMatchers.eq(43), any(Pageable.class)))
                .thenAnswer(invocation -> {
                    Pageable pageable = invocation.getArgument(1);
                    return new PageImpl<>(List.of(lead), pageable, 1);
                });
        when(leadActionRepository.findMostRecentTimestampByLeadId(9)).thenReturn(null);

        assertEquals(1, scoringService.recalculateForCustomer(43));

        verify(leadRepository).findByCustomerCustomerId(org.mockito.ArgumentMatchers.eq(43), any(Pageable.class));
        verify(leadRepository).save(lead);
    }

    private Lead lead(int id) {
        Lead lead = new Lead();
        lead.setLeadId(id);
        lead.setStatus("scheduled");
        return lead;
    }
}
