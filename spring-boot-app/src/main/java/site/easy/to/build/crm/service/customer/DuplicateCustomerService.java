package site.easy.to.build.crm.service.customer;

import java.util.List;
import java.util.Set;

/** Module 1, UC-2 Detect Duplicate Customers and UC-3 Merge Duplicate Customers. */
public interface DuplicateCustomerService {

    /**
     * Groups customers with the same email, phone or name. Groups matched by email come first, then phone, then name.
     * @throws IllegalStateException if fewer than two customers exist
     */
    List<DuplicateGroup> findDuplicates();

    /** @throws CustomerNotFoundException if one of the customers does not exist */
    CustomerComparison compare(int firstId, int secondId);

    /** Merges and keeps every field value of the kept customer. */
    void merge(int keepId, int removeId);

    /**
     * Moves the leads, tickets and contracts of the removed customer to the kept one, then deletes the removed
     * customer and its login. Everything happens in one transaction.
     * @param fieldsFromRemoved keys of the fields whose value is taken from the removed customer
     * @throws CustomerNotFoundException if one of the customers does not exist
     */
    void merge(int keepId, int removeId, Set<String> fieldsFromRemoved);

    /** One of the customers to merge was deleted in the meantime. */
    class CustomerNotFoundException extends RuntimeException {
        public CustomerNotFoundException() {
            super("One of these customers no longer exists. Please find duplicates again.");
        }
    }
}
