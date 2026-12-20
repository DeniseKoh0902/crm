package site.easy.to.build.crm.service.lead.scoring;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.LeadAction;
import site.easy.to.build.crm.repository.CustomerRepository;
import site.easy.to.build.crm.repository.LeadActionRepository;
import site.easy.to.build.crm.repository.LeadRepository;
import site.easy.to.build.crm.service.customer.CustomerServiceImpl;
import site.easy.to.build.crm.service.lead.LeadActionServiceImpl;
import site.easy.to.build.crm.service.lead.LeadServiceImpl;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeadScoringRecalculationHooksTest {
    @Mock private LeadRepository leadRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private LeadActionRepository leadActionRepository;
    @Mock private LeadScoringService leadScoringService;

    @InjectMocks private LeadServiceImpl leadService;
    @InjectMocks private CustomerServiceImpl customerService;
    @InjectMocks private LeadActionServiceImpl leadActionService;

    @Test
    void creatingLeadRecalculatesAndPersistsItsScore() {
        Lead lead = new Lead();
        lead.setLeadId(1);
        when(leadRepository.save(lead)).thenReturn(lead);

        leadService.save(lead);

        verify(leadScoringService).recalculate(lead);
    }

    @Test
    void updatingLeadRecalculatesItsScore() {
        Lead lead = new Lead();
        lead.setLeadId(2);
        when(leadRepository.save(lead)).thenReturn(lead);

        leadService.save(lead);

        verify(leadScoringService).recalculate(lead);
    }

    @Test
    void customerPhoneOrEmailChangeRefreshesScoresForThatCustomer() {
        Customer previous = new Customer();
        previous.setCustomerId(43);
        previous.setPhone("old phone");
        previous.setEmail("old@example.test");
        Customer updated = new Customer();
        updated.setCustomerId(43);
        updated.setPhone("new phone");
        updated.setEmail("new@example.test");
        when(customerRepository.findByCustomerId(43)).thenReturn(previous);
        when(customerRepository.save(updated)).thenReturn(updated);

        customerService.save(updated);

        verify(leadScoringService).recalculateForCustomer(43);
    }

    @Test
    void customerPhoneOnlyChangeRefreshesScoresForThatCustomer() {
        Customer previous = new Customer();
        previous.setCustomerId(43);
        previous.setPhone("old phone");
        previous.setEmail("same@example.test");
        Customer updated = new Customer();
        updated.setCustomerId(43);
        updated.setPhone("new phone");
        updated.setEmail("same@example.test");
        when(customerRepository.findByCustomerId(43)).thenReturn(previous);
        when(customerRepository.save(updated)).thenReturn(updated);

        customerService.save(updated);

        verify(leadScoringService).recalculateForCustomer(43);
    }

    @Test
    void customerEmailOnlyChangeRefreshesScoresForThatCustomer() {
        Customer previous = new Customer();
        previous.setCustomerId(43);
        previous.setPhone("same phone");
        previous.setEmail("old@example.test");
        Customer updated = new Customer();
        updated.setCustomerId(43);
        updated.setPhone("same phone");
        updated.setEmail("new@example.test");
        when(customerRepository.findByCustomerId(43)).thenReturn(previous);
        when(customerRepository.save(updated)).thenReturn(updated);

        customerService.save(updated);

        verify(leadScoringService).recalculateForCustomer(43);
    }

    @Test
    void unrelatedCustomerUpdateDoesNotRefreshLeadScores() {
        Customer previous = new Customer();
        previous.setCustomerId(43);
        previous.setPhone("same phone");
        previous.setEmail("same@example.test");
        Customer updated = new Customer();
        updated.setCustomerId(43);
        updated.setPhone("same phone");
        updated.setEmail("same@example.test");
        when(customerRepository.findByCustomerId(43)).thenReturn(previous);
        when(customerRepository.save(updated)).thenReturn(updated);

        customerService.save(updated);

        org.mockito.Mockito.verifyNoInteractions(leadScoringService);
    }

    @Test
    void savingLeadActionRecalculatesItsLeadAfterSavingTheAction() {
        Lead lead = new Lead();
        lead.setLeadId(9);
        LeadAction action = new LeadAction();
        action.setLead(lead);

        leadActionService.save(action);

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(leadActionRepository, leadScoringService);
        order.verify(leadActionRepository).save(action);
        order.verify(leadScoringService).recalculateLead(9);
    }
}
