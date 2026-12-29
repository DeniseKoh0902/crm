package site.easy.to.build.crm.service.segment;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Segment;
import site.easy.to.build.crm.entity.SegmentCriteria;
import site.easy.to.build.crm.repository.SegmentRepository;
import site.easy.to.build.crm.service.audit.AuditLogService;
import site.easy.to.build.crm.service.customer.CustomerService;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@Service
public class CustomerSegmentServiceImpl implements CustomerSegmentService {

    static final String REQUIRED = "Segment name and at least one rule are required.";
    static final String NAME_LENGTH = "Segment name must be 3 to 50 characters.";
    static final String RULE_LENGTH = "Each rule can have at most 255 characters.";
    static final String NAME_USED = "A segment with this name already exists.";
    static final String IN_USE = "This segment is used by a scheduled campaign and cannot be deleted.";
    static final String NOT_FOUND = "This segment no longer exists.";

    private final SegmentRepository segmentRepository;
    private final CustomerService customerService;
    private final AuditLogService auditLogService;

    public CustomerSegmentServiceImpl(SegmentRepository segmentRepository, CustomerService customerService,
                                      AuditLogService auditLogService) {
        this.segmentRepository = segmentRepository;
        this.customerService = customerService;
        this.auditLogService = auditLogService;
    }

    @Override
    @Transactional
    public Segment create(String name, SegmentCriteria criteria) {
        String validName = validate(null, name, criteria);
        Segment saved = save(new Segment(validName, criteria, LocalDateTime.now()));
        audit("CREATE_SEGMENT", saved);
        return saved;
    }

    @Override
    @Transactional
    public Segment update(int segmentId, String name, SegmentCriteria criteria) {
        Segment segment = require(segmentId);
        String validName = validate(segmentId, name, criteria);
        segment.setName(validName);
        segment.setCriteria(criteria);
        Segment saved = save(segment);
        audit("UPDATE_SEGMENT", saved);
        return saved;
    }

    @Override
    @Transactional
    public void delete(int segmentId) {
        Segment segment = require(segmentId);
        try {
            segmentRepository.delete(segment);
            segmentRepository.flush();
        } catch (DataIntegrityViolationException e) {
            // Another table (Module 5 campaigns) has a foreign key to this segment.
            throw new IllegalStateException(IN_USE, e);
        }
        audit("DELETE_SEGMENT", segment);
    }

    @Override
    public Segment findById(int segmentId) {
        return segmentRepository.findById(segmentId).orElse(null);
    }

    @Override
    public List<Segment> findAll() {
        return segmentRepository.findAllByOrderByNameAsc();
    }

    @Override
    public List<Integer> findCustomerIds(int segmentId) {
        return findCustomers(require(segmentId).getCriteria()).stream().map(Customer::getCustomerId).toList();
    }

    @Override
    public List<Customer> findCustomers(SegmentCriteria criteria) {
        return customerService.findAll().stream().filter(criteria::matches).toList();
    }

    @Override
    public Map<Integer, Long> countCustomers() {
        List<Customer> customers = customerService.findAll();
        Map<Integer, Long> counts = new HashMap<>();
        for (Segment segment : segmentRepository.findAll()) {
            counts.put(segment.getId(), customers.stream().filter(segment.getCriteria()::matches).count());
        }
        return counts;
    }

    /** Checks the input (UC-1 step 9) and returns the trimmed name. */
    private String validate(Integer segmentId, String name, SegmentCriteria criteria) {
        if (name == null || name.isBlank() || criteria == null || criteria.isEmpty()) {
            throw new IllegalArgumentException(REQUIRED);
        }
        String trimmed = name.trim();
        if (trimmed.length() < 3 || trimmed.length() > 50) {
            throw new IllegalArgumentException(NAME_LENGTH);
        }
        if (Stream.of(criteria.getCountry(), criteria.getState(), criteria.getCity(), criteria.getPosition())
                .anyMatch(rule -> rule != null && rule.length() > 255)) {
            throw new IllegalArgumentException(RULE_LENGTH);
        }
        Segment sameName = segmentRepository.findByNameIgnoreCase(trimmed);
        if (sameName != null && !sameName.getId().equals(segmentId)) {
            throw new IllegalArgumentException(NAME_USED);
        }
        return trimmed;
    }

    private Segment save(Segment segment) {
        try {
            return segmentRepository.saveAndFlush(segment);
        } catch (DataIntegrityViolationException e) {
            // Someone else saved the same name after validate() checked it.
            throw new IllegalArgumentException(NAME_USED, e);
        }
    }

    private Segment require(int segmentId) {
        return segmentRepository.findById(segmentId).orElseThrow(() -> new IllegalArgumentException(NOT_FOUND));
    }

    private void audit(String action, Segment segment) {
        auditLogService.record(SecurityContextHolder.getContext().getAuthentication(), action,
                "Segment #" + segment.getId(), segment.getName());
    }
}
