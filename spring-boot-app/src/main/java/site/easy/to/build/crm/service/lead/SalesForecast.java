package site.easy.to.build.crm.service.lead;

import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.PipelineStage;

import java.math.BigDecimal;
import java.util.List;

/** The result of a sales forecast (UC-10). The total is the sum of the weighted values. */
public record SalesForecast(BigDecimal total, List<StageRow> stages, List<LeadRow> leads) {

    /** One line of the table by stage. */
    public record StageRow(PipelineStage stage, int leadCount, BigDecimal totalValue, BigDecimal weightedValue) {
    }

    /** One lead with its estimated value x score / 100. */
    public record LeadRow(Lead lead, BigDecimal weightedValue) {
    }
}
