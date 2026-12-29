package site.easy.to.build.crm.service.customer;

import site.easy.to.build.crm.entity.Customer;

import java.util.List;

/** Two customers side by side, for the merge page (UC-3 steps 2 and 4). */
public record CustomerComparison(Side first, Side second, List<Field> fields) {

    /** One customer and how many records would move if it is removed. */
    public record Side(Customer customer, int leads, int tickets, int contracts) {
    }

    /** One customer field. {@code key} is the name used by {@link DuplicateCustomerService#merge(int, int, java.util.Set)}. */
    public record Field(String key, String label, String first, String second, boolean different) {
    }
}
