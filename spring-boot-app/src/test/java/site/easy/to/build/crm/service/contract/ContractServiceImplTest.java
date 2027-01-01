package site.easy.to.build.crm.service.contract;

import jakarta.persistence.ManyToOne;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.repository.ContractRepository;
import site.easy.to.build.crm.repository.ContractVersionRepository;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Unit tests for what customers can see and for deleting contracts (no database needed). */
class ContractServiceImplTest {

    private final ContractRepository contracts = mock(ContractRepository.class);
    private final ContractVersionRepository versions = mock(ContractVersionRepository.class);
    private final ContractServiceImpl service = new ContractServiceImpl(contracts, versions);

    @Test
    void aNewContractGetsItsFirstVersion() {
        Contract contract = new Contract();

        service.save(contract);

        verify(versions).saveIfChanged(contract, "Created", "System");
    }

    @ParameterizedTest
    @CsvSource({"active,true", "expired,true", "draft,false", "pending-approval,false", "rejected,false", "canceled,false", "archived,false"})
    void customersOnlySeeActiveAndExpiredContracts(String status, boolean visible) {
        Contract contract = new Contract();
        contract.setStatus(status);

        assertThat(service.isVisibleToCustomer(contract)).isEqualTo(visible);
    }

    @Test
    void customerListAndCountUseTheSameStatuses() {
        List<String> visible = List.of("active", "expired");

        service.getContractsVisibleToCustomer(7);
        service.getRecentCustomerContracts(7, 10);
        service.countByCustomerId(7);

        verify(contracts).findByCustomerCustomerIdAndStatusIn(7, visible);
        verify(contracts).findByCustomerCustomerIdAndStatusInOrderByCreatedAtDesc(eq(7), eq(visible), any());
        verify(contracts).countByCustomerCustomerIdAndStatusIn(7, visible);
    }

    @Test
    void deletingAContractNeverCascadesToItsLead() throws Exception {
        assertThat(Contract.class.getDeclaredField("lead").getAnnotation(ManyToOne.class).cascade()).isEmpty();
    }
}
