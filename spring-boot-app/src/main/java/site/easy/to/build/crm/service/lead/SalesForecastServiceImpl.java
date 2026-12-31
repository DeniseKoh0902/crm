package site.easy.to.build.crm.service.lead;

import org.springframework.stereotype.Service;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.PipelineStage;
import site.easy.to.build.crm.repository.LeadRepository;
import site.easy.to.build.crm.service.lead.SalesForecast.LeadRow;
import site.easy.to.build.crm.service.lead.SalesForecast.StageRow;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
public class SalesForecastServiceImpl implements SalesForecastService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final List<PipelineStage> OPEN_STAGES =
            Arrays.stream(PipelineStage.values()).filter(PipelineStage::isOpen).toList();

    private final LeadRepository leadRepository;

    public SalesForecastServiceImpl(LeadRepository leadRepository) {
        this.leadRepository = leadRepository;
    }

    @Override
    public SalesForecast forecast(LocalDate from, LocalDate to) {
        if (from == null || to == null) {
            throw new IllegalArgumentException("Please enter a valid From Date and To Date.");
        }
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("End date must be on or after the start date.");
        }

        List<LeadRow> leads = leadRepository
                .findByPipelineStageInAndExpectedCloseDateBetweenOrderByExpectedCloseDateAscLeadIdAsc(OPEN_STAGES, from, to)
                .stream().map(lead -> new LeadRow(lead, weightedValue(lead))).toList();

        BigDecimal total = ZERO;
        List<StageRow> stages = new ArrayList<>();
        for (PipelineStage stage : OPEN_STAGES) {
            StageRow row = stageRow(stage, leads);
            stages.add(row);
            total = total.add(row.weightedValue());
        }
        return new SalesForecast(total, stages, leads);
    }

    private StageRow stageRow(PipelineStage stage, List<LeadRow> leads) {
        int count = 0;
        BigDecimal totalValue = ZERO;
        BigDecimal weightedValue = ZERO;
        for (LeadRow row : leads) {
            if (row.lead().getPipelineStage() == stage) {
                count++;
                totalValue = totalValue.add(estimatedValue(row.lead()));
                weightedValue = weightedValue.add(row.weightedValue());
            }
        }
        return new StageRow(stage, count, totalValue, weightedValue);
    }

    // Each lead is rounded before adding, so the list and the table always add up to the total
    private BigDecimal weightedValue(Lead lead) {
        return estimatedValue(lead).multiply(BigDecimal.valueOf(lead.getLeadScore()))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal estimatedValue(Lead lead) {
        return lead.getEstimatedValue() == null ? ZERO : lead.getEstimatedValue();
    }
}
