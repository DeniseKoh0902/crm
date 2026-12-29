package site.easy.to.build.crm.service.customer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.security.core.Authentication;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.CustomerLoginInfo;
import site.easy.to.build.crm.service.audit.AuditLogService;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.settings.ContractEmailSettingsService;
import site.easy.to.build.crm.service.settings.LeadEmailSettingsService;
import site.easy.to.build.crm.service.settings.TicketEmailSettingsService;
import site.easy.to.build.crm.service.ticket.TicketService;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Unit tests for Module 1, UC-2 Detect Duplicate Customers and UC-3 Merge Duplicate Customers (no database needed). */
class DuplicateCustomerServiceImplTest {

    private final CustomerService customerService = mock(CustomerService.class);
    private final CustomerLoginInfoService loginService = mock(CustomerLoginInfoService.class);
    private final LeadService leadService = mock(LeadService.class);
    private final TicketService ticketService = mock(TicketService.class);
    private final ContractService contractService = mock(ContractService.class);
    private final LeadEmailSettingsService leadSettings = mock(LeadEmailSettingsService.class);
    private final AuditLogService auditLogService = mock(AuditLogService.class);
    private DuplicateCustomerServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DuplicateCustomerServiceImpl(customerService, loginService, leadService, ticketService, contractService,
                leadSettings, mock(TicketEmailSettingsService.class), mock(ContractEmailSettingsService.class), auditLogService);
    }

    @Test
    void valuesArePreparedForComparison() {
        assertThat(DuplicateCustomerServiceImpl.normalizePhone("+60 12-345 6789")).isEqualTo("0123456789");
        assertThat(DuplicateCustomerServiceImpl.normalizePhone("012-3456789")).isEqualTo("0123456789");
        assertThat(DuplicateCustomerServiceImpl.normalizeEmail(" Ali@Example.com ")).isEqualTo("ali@example.com");
        assertThat(DuplicateCustomerServiceImpl.normalizeName("  Ali   Bin Abu ")).isEqualTo("ali bin abu");
    }

    @Test
    void chainOfMatchesFormsOneGroup() {
        when(customerService.findAll()).thenReturn(List.of(
                customer(1, "Ali", "ali@x.com", "012-345 6789"),
                customer(2, "Ali B", "b@x.com", "+60123456789"),
                customer(3, "Carl", "B@x.com", null),
                customer(4, "Dina", "d@x.com", null)));

        List<DuplicateGroup> groups = service.findDuplicates();

        assertThat(groups).hasSize(1);
        assertThat(groups.get(0).members()).extracting(m -> m.customer().getCustomerId()).containsExactly(1, 2, 3);
        assertThat(groups.get(0).members()).extracting(DuplicateGroup.Member::reasons).containsExactly(
                List.of("Same phone"), List.of("Same email", "Same phone"), List.of("Same email"));
    }

    @Test
    void emailGroupsComeFirstThenPhoneThenName() {
        when(customerService.findAll()).thenReturn(List.of(
                customer(1, "Same", "1@x.com", null), customer(2, "same", "2@x.com", null),
                customer(3, "C", "3@x.com", "011"), customer(4, "D", "4@x.com", "0-11"),
                customer(5, "E", "5@x.com", null), customer(6, "F", "5@X.com", null)));

        assertThat(service.findDuplicates()).extracting(g -> g.members().get(0).customer().getCustomerId())
                .containsExactly(5, 3, 1);
    }

    @Test
    void emptyValuesNeverMatch() {
        when(customerService.findAll()).thenReturn(List.of(customer(1, "A", null, ""), customer(2, "B", null, " - ")));

        assertThat(service.findDuplicates()).isEmpty();
    }

    @Test
    void atLeastTwoCustomersAreNeeded() {
        when(customerService.findAll()).thenReturn(List.of(customer(1, "A", null, null)));

        assertThatThrownBy(() -> service.findDuplicates()).hasMessage("At least two customers are needed to check for duplicates.");
    }

    @Test
    void mergeMovesRecordsThenDeletesCustomerThenLogin() {
        Customer keep = withLogin(customer(7, "Ali", "ali@x.com", "011"), 70);
        Customer remove = withLogin(customer(12, "Ali Abu", "abu@x.com", "022"), 120);
        when(customerService.findById(7)).thenReturn(keep);
        when(customerService.findById(12)).thenReturn(remove);
        when(leadService.moveToCustomer(remove, keep)).thenReturn(1);
        when(ticketService.moveToCustomer(remove, keep)).thenReturn(1);
        when(contractService.moveToCustomer(remove, keep)).thenReturn(2);

        service.merge(7, 12, Set.of("email", "phone"));

        assertThat(keep.getName()).isEqualTo("Ali");
        assertThat(keep.getPhone()).isEqualTo("022");
        assertThat(keep.getEmail()).isEqualTo("abu@x.com");
        assertThat(keep.getCustomerLoginInfo().getEmail()).isEqualTo("abu@x.com");
        InOrder order = inOrder(leadService, leadSettings, customerService, loginService);
        order.verify(leadService).moveToCustomer(remove, keep);
        order.verify(leadSettings).deleteByCustomerId(120);
        order.verify(customerService).delete(remove);
        order.verify(loginService).delete(remove.getCustomerLoginInfo());
        verify(auditLogService).record((Authentication) any(), eq("MERGE_CUSTOMERS"), eq("Customer #7"),
                eq("Merged customer #12 into #7 (1 lead, 1 ticket, 2 contracts moved)"));
    }

    @Test
    void mergeStopsWhenACustomerNoLongerExists() {
        when(customerService.findById(7)).thenReturn(customer(7, "Ali", "a@x.com", null));

        assertThatThrownBy(() -> service.merge(7, 12))
                .hasMessage("One of these customers no longer exists. Please find duplicates again.");
        verify(customerService, never()).save(any());
        verify(customerService, never()).delete(any());
    }

    @Test
    void aCustomerCannotBeMergedWithItself() {
        assertThatThrownBy(() -> service.merge(7, 7)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(customerService);
    }

    private static Customer customer(int id, String name, String email, String phone) {
        Customer c = new Customer();
        c.setCustomerId(id);
        c.setName(name);
        c.setEmail(email);
        c.setPhone(phone);
        return c;
    }

    private static Customer withLogin(Customer customer, int loginId) {
        CustomerLoginInfo login = new CustomerLoginInfo();
        login.setId(loginId);
        login.setEmail(customer.getEmail());
        customer.setCustomerLoginInfo(login);
        return customer;
    }
}
