package site.easy.to.build.crm.service.segment;

import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Segment;
import site.easy.to.build.crm.entity.SegmentCriteria;

import java.util.List;
import java.util.Map;

/** Module 1, UC-1 Segment Customers. Module 5 uses {@link #findCustomerIds(int)} to choose campaign recipients. */
public interface CustomerSegmentService {

    /** @throws IllegalArgumentException with a message for the user if the name or rules are not valid */
    Segment create(String name, SegmentCriteria criteria);

    /** @throws IllegalArgumentException with a message for the user if the name or rules are not valid */
    Segment update(int segmentId, String name, SegmentCriteria criteria);

    /** @throws IllegalStateException if a campaign uses the segment */
    void delete(int segmentId);

    /** The segment, or null if it does not exist. */
    Segment findById(int segmentId);

    List<Segment> findAll();

    /**
     * IDs of the customers who match the segment now. The rules are checked on every call.
     * @throws IllegalArgumentException if the segment does not exist
     */
    List<Integer> findCustomerIds(int segmentId);

    /** Customers who match the rules, for the preview before saving. */
    List<Customer> findCustomers(SegmentCriteria criteria);

    /** Number of matching customers for every segment, by segment ID. */
    Map<Integer, Long> countCustomers();
}
