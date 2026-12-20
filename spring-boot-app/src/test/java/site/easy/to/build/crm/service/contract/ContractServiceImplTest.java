package site.easy.to.build.crm.service.contract;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.PipelineStage;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.repository.ContractRepository;
import site.easy.to.build.crm.repository.LeadRepository;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContractServiceImplTest {
    @Mock private ContractRepository contractRepository;
    @Mock private LeadRepository leadRepository;

    private ContractServiceImpl contractService;
    private Lead lead;
    private User employee;
    private Customer customer;

    @BeforeEach
    void setUp() {
        contractService = new ContractServiceImpl(contractRepository, leadRepository);
        employee = new User();
        employee.setId(12);
        customer = new Customer();
        customer.setCustomerId(43);
        lead = new Lead();
        lead.setLeadId(7);
        lead.setName("Won prospect");
        lead.setPipelineStage(PipelineStage.WON);
        lead.setEmployee(employee);
        lead.setCustomer(customer);
    }

    @Test
    void conversionLinksWonLeadCustomerAndCreatorAndUsesWriteLockedLead() {
        Contract contract = new Contract();
        contract.setSubject("Won prospect");
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);
        when(contractRepository.findByLead_LeadId(7)).thenReturn(Optional.empty());
        when(contractRepository.save(contract)).thenAnswer(invocation -> {
            contract.setContractId(99);
            return contract;
        });

        Contract created = contractService.convertWonLead(contract, 7, employee, false);

        assertSame(contract, created);
        assertSame(lead, created.getLead());
        assertSame(customer, created.getCustomer());
        assertSame(employee, created.getUser());
        assertEquals(99, created.getContractId());
        verify(leadRepository).findByLeadIdForUpdate(7);
        verify(contractRepository).save(contract);
    }

    @Test
    void conversionRejectsLeadThatIsNotWon() {
        lead.setPipelineStage(PipelineStage.QUALIFIED);
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);
        when(contractRepository.findByLead_LeadId(7)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class,
                () -> contractService.convertWonLead(new Contract(), 7, employee, false));

        verify(contractRepository, never()).save(any(Contract.class));
    }

    @Test
    void conversionRejectsEmployeeNotAssignedToLead() {
        User otherEmployee = new User();
        otherEmployee.setId(99);
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);

        assertThrows(AccessDeniedException.class,
                () -> contractService.convertWonLead(new Contract(), 7, otherEmployee, false));

        verify(contractRepository, never()).save(any(Contract.class));
    }

    @Test
    void conversionFormLookupRequiresWonAndEmployeeAssignment() {
        when(leadRepository.findByLeadId(7)).thenReturn(lead);

        assertSame(lead, contractService.findWonLeadForConversion(7, 12, false));
        assertThrows(AccessDeniedException.class,
                () -> contractService.findWonLeadForConversion(7, 99, false));

        lead.setPipelineStage(PipelineStage.LOST);
        assertThrows(IllegalArgumentException.class,
                () -> contractService.findWonLeadForConversion(7, 12, false));
    }

    @Test
    void managerCanConvertAndRepeatedConversionReturnsExistingContract() {
        Contract existing = new Contract();
        existing.setContractId(100);
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);
        when(contractRepository.findByLead_LeadId(7)).thenReturn(Optional.of(existing));

        Contract result = contractService.convertWonLead(new Contract(), 7, employee, true);

        assertSame(existing, result);
        verify(contractRepository, never()).save(any(Contract.class));
    }

    @Test
    void existingStandaloneContractSaveRemainsAvailable() {
        Contract standalone = new Contract();
        when(contractRepository.save(standalone)).thenReturn(standalone);

        assertSame(standalone, contractService.save(standalone));

        verify(contractRepository).save(standalone);
        verify(leadRepository, never()).findByLeadIdForUpdate(org.mockito.ArgumentMatchers.anyInt());
    }
}
