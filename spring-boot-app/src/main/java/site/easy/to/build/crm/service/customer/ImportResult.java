package site.easy.to.build.crm.service.customer;

import java.util.List;

/** Summary of a CSV import (UC-4 step 8). */
public record ImportResult(int totalRows, int importedRows, List<RejectedRow> rejectedRows) {

    /** @param rowNumber row in the spreadsheet; the header is row 1 */
    public record RejectedRow(int rowNumber, String email, String reason) {
    }
}
