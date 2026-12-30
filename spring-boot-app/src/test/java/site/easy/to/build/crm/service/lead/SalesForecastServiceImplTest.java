package site.easy.to.build.crm.service.lead;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.PipelineStage;
import site.easy.to.build.crm.repository.LeadRepository;
import site.easy.to.build.crm.service.lead.SalesForecast.StageRow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static site.easy.to.build.crm.entity.PipelineStage.*;

/** Unit tests for Module 2, UC-10 Generate Sales Forecast Report (no database needed). */
class SalesForecastServiceImplTest {

    private static final LocalDate FROM = LocalDate.of(2027, 1, 1);
    private static final LocalDate TO = LocalDate.of(2027, 1, 31);

    private final LeadRepository leadRepository = mock(LeadRepository.class);
    private final SalesForecastServiceImpl service = new SalesForecastServiceImpl(leadRepository);

    @ParameterizedTest
    @CsvSource({
            "10000.00, 80, 8000.00",
            "999.99, 55, 549.99",       // 549.9945
            "0.10, 5, 0.01",            // 0.005 is rounded up
            "0.08, 5, 0.00",
            "5000.00, 0, 0.00",
            "5000.00, 100, 5000.00",
            "9999999999.99, 100, 9999999999.99",
            ", 80, 0.00"})              // no estimated value counts as RM 0
    void weightedValueIsValueTimesScore(String value, int score, String weighted) {
        leadsInPeriod(lead(NEW, value, score));

        SalesForecast forecast = service.forecast(FROM, TO);

        assertThat(forecast.leads().get(0).weightedValue()).hasToString(weighted);
        assertThat(forecast.total()).hasToString(weighted);
    }

    @Test
    void stagesAndTotalAddUp() {
        leadsInPeriod(lead(NEW, "1000", 50), lead(PROPOSAL, "2000.50", 70), lead(PROPOSAL, null, 90), lead(NEGOTIATION, "300", 100));

        SalesForecast forecast = service.forecast(FROM, TO);

        assertThat(forecast.stages()).extracting(StageRow::stage).containsExactly(NEW, QUALIFIED, PROPOSAL, NEGOTIATION);
        assertThat(forecast.stages()).extracting(StageRow::leadCount).containsExactly(1, 0, 2, 1);
        assertThat(forecast.stages()).extracting(row -> row.totalValue().toString()).containsExactly("1000.00", "0.00", "2000.50", "300.00");
        assertThat(forecast.stages()).extracting(row -> row.weightedValue().toString()).containsExactly("500.00", "0.00", "1400.35", "300.00");
        assertThat(forecast.total()).hasToString("2200.35");
        assertThat(forecast.leads()).hasSize(4);
    }

    // Three times 0.005 is 0.015, but the list shows 0.01 three times, so the total must be 0.03
    @Test
    void totalIsTheSumOfTheRoundedValues() {
        leadsInPeriod(lead(NEW, "0.10", 5), lead(NEW, "0.10", 5), lead(QUALIFIED, "0.10", 5));

        assertThat(service.forecast(FROM, TO).total()).hasToString("0.03");
    }

    @Test
    void largestValuesDoNotOverflow() {
        leadsInPeriod(lead(NEW, "9999999999.99", 100), lead(NEW, "9999999999.99", 100));

        assertThat(service.forecast(FROM, TO).total()).hasToString("19999999999.98");
    }

    @Test
    void periodWithoutLeadsIsZero() {
        SalesForecast forecast = service.forecast(FROM, TO);

        assertThat(forecast.total()).hasToString("0.00");
        assertThat(forecast.leads()).isEmpty();
    }

    @Test
    void onlyReadsOpenLeadsOfThePeriod() {
        service.forecast(FROM, TO);

        verify(leadRepository).findByPipelineStageInAndExpectedCloseDateBetweenOrderByExpectedCloseDateAscLeadIdAsc(
                List.of(NEW, QUALIFIED, PROPOSAL, NEGOTIATION), FROM, TO);
        verifyNoMoreInteractions(leadRepository);
    }

    @Test
    void oneDayIsAllowedButEndBeforeStartIsNot() {
        assertThat(service.forecast(FROM, FROM).total()).hasToString("0.00");

        assertRefused(FROM, FROM.minusDays(1), "End date must be on or after the start date.");
    }

    @Test
    void bothDatesAreNeeded() {
        assertRefused(null, TO, "Please enter a valid From Date and To Date.");
        assertRefused(FROM, null, "Please enter a valid From Date and To Date.");
    }

    // ---- helpers ----

    private void assertRefused(LocalDate from, LocalDate to, String message) {
        assertThatThrownBy(() -> service.forecast(from, to)).isInstanceOf(IllegalArgumentException.class).hasMessage(message);
    }

    private void leadsInPeriod(Lead... leads) {
        when(leadRepository.findByPipelineStageInAndExpectedCloseDateBetweenOrderByExpectedCloseDateAscLeadIdAsc(any(), eq(FROM), eq(TO)))
                .thenReturn(List.of(leads));
    }

    private static Lead lead(PipelineStage stage, String value, int score) {
        Lead lead = new Lead();
        lead.setPipelineStage(stage);
        lead.setEstimatedValue(value == null ? null : new BigDecimal(value).setScale(2)); // 2 decimals, like the database
        lead.setLeadScore(score);
        return lead;
    }
}
