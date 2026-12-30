package site.easy.to.build.crm.service.lead;

import java.time.LocalDate;

/** Estimates future sales from the open leads (UC-10). */
public interface SalesForecastService {

    /**
     * Uses the open leads that should close in the period, including both dates. Changes no data.
     * @throws IllegalArgumentException with the message to show, if a date is missing or the end is before the start
     */
    SalesForecast forecast(LocalDate from, LocalDate to);
}
