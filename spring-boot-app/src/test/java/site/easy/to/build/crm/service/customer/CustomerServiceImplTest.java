package site.easy.to.build.crm.service.customer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.repository.CustomerRepository;
import site.easy.to.build.crm.service.lead.LeadScoringService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Unit tests for the lead score update (Module 2, UC-7) when a customer is saved (no database needed). */
class CustomerServiceImplTest {

    private CustomerRepository customerRepository;
    private LeadScoringService leadScoringService;
    private CustomerServiceImpl service;

    @BeforeEach
    void setUp() {
        customerRepository = mock(CustomerRepository.class);
        leadScoringService = mock(LeadScoringService.class);
        service = new CustomerServiceImpl(customerRepository, leadScoringService);
    }

    @Test
    void savingAnExistingCustomerRecalculatesItsLeads() {
        Customer customer = new Customer();
        customer.setCustomerId(5);
        when(customerRepository.save(customer)).thenReturn(customer);

        assertThat(service.save(customer)).isSameAs(customer);

        InOrder order = inOrder(customerRepository, leadScoringService);
        order.verify(customerRepository).save(customer);
        order.verify(leadScoringService).recalculateForCustomer(5);
    }

    @Test
    void savingANewCustomerRecalculatesNothing() {
        Customer customer = new Customer();
        when(customerRepository.save(customer)).thenAnswer(call -> {
            customer.setCustomerId(6); // the database gives the ID
            return customer;
        });

        service.save(customer);

        verifyNoInteractions(leadScoringService);
    }
}
