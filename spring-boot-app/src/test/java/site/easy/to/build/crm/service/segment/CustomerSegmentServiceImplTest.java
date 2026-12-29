package site.easy.to.build.crm.service.segment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Segment;
import site.easy.to.build.crm.entity.SegmentCriteria;
import site.easy.to.build.crm.repository.SegmentRepository;
import site.easy.to.build.crm.service.audit.AuditLogService;
import site.easy.to.build.crm.service.customer.CustomerService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Unit tests for Module 1, UC-1 Segment Customers (no database needed). */
class CustomerSegmentServiceImplTest {

    private static final SegmentCriteria MALAYSIA = new SegmentCriteria("Malaysia", null, null, null);

    private SegmentRepository repository;
    private CustomerService customerService;
    private AuditLogService auditLogService;
    private CustomerSegmentServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(SegmentRepository.class);
        customerService = mock(CustomerService.class);
        auditLogService = mock(AuditLogService.class);
        service = new CustomerSegmentServiceImpl(repository, customerService, auditLogService);
        when(repository.saveAndFlush(any())).thenAnswer(call -> {
            Segment s = call.getArgument(0);
            s.setId(7);
            return s;
        });
    }

    @Test
    void createSavesTrimmedNameAndRecordsIt() {
        Segment saved = service.create("  KL customers ", MALAYSIA);

        assertThat(saved.getName()).isEqualTo("KL customers");
        assertThat(saved.getCreatedAt()).isNotNull();
        verify(auditLogService).record((org.springframework.security.core.Authentication) any(),
                eq("CREATE_SEGMENT"), eq("Segment #7"), eq("KL customers"));
    }

    @Test
    void nameAndOneRuleAreRequired() {
        assertThatThrownBy(() -> service.create(" ", MALAYSIA)).hasMessage(CustomerSegmentServiceImpl.REQUIRED);
        assertThatThrownBy(() -> service.create("KL", new SegmentCriteria(" ", "", null, null)))
                .hasMessage(CustomerSegmentServiceImpl.REQUIRED);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void nameMustHave3To50Characters() {
        assertThatThrownBy(() -> service.create("KL", MALAYSIA)).hasMessage(CustomerSegmentServiceImpl.NAME_LENGTH);
        assertThatThrownBy(() -> service.create("x".repeat(51), MALAYSIA)).hasMessage(CustomerSegmentServiceImpl.NAME_LENGTH);
        assertThat(service.create("abc", MALAYSIA)).isNotNull();
        assertThat(service.create("x".repeat(50), MALAYSIA)).isNotNull();
    }

    @Test
    void nameOfAnotherSegmentIsRejectedButOwnNameIsAllowed() {
        Segment existing = segment(3, MALAYSIA);
        when(repository.findByNameIgnoreCase("Segment 3")).thenReturn(existing);
        when(repository.findById(3)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.create("Segment 3", MALAYSIA)).hasMessage(CustomerSegmentServiceImpl.NAME_USED);
        assertThat(service.update(3, "Segment 3", MALAYSIA)).isNotNull();
    }

    @Test
    void customersMustMatchEveryRuleIgnoringCase() {
        when(customerService.findAll()).thenReturn(List.of(
                customer(1, "MALAYSIA", "kuala lumpur "),
                customer(2, "Malaysia", "Ipoh"),
                customer(3, "Singapore", "Kuala Lumpur"),
                customer(4, null, null)));
        when(repository.findById(3)).thenReturn(Optional.of(segment(3, new SegmentCriteria("Malaysia", "", "Kuala Lumpur", null))));

        assertThat(service.findCustomerIds(3)).containsExactly(1);
    }

    @Test
    void customersAddedLaterAreIncluded() {
        when(repository.findById(3)).thenReturn(Optional.of(segment(3, MALAYSIA)));
        when(customerService.findAll()).thenReturn(List.of()).thenReturn(List.of(customer(9, "Malaysia", null)));

        assertThat(service.findCustomerIds(3)).isEmpty();
        assertThat(service.findCustomerIds(3)).containsExactly(9);
    }

    @Test
    void segmentUsedByACampaignIsNotDeleted() {
        when(repository.findById(3)).thenReturn(Optional.of(segment(3, MALAYSIA)));
        doThrow(new DataIntegrityViolationException("foreign key")).when(repository).flush();

        assertThatThrownBy(() -> service.delete(3)).isInstanceOf(IllegalStateException.class)
                .hasMessage("This segment is used by a scheduled campaign and cannot be deleted.");
        verifyNoInteractions(auditLogService);
    }

    private static Segment segment(int id, SegmentCriteria criteria) {
        Segment segment = new Segment("Segment " + id, criteria, LocalDateTime.now());
        segment.setId(id);
        return segment;
    }

    private static Customer customer(int id, String country, String city) {
        Customer c = new Customer();
        c.setCustomerId(id);
        c.setCountry(country);
        c.setCity(city);
        return c;
    }
}
