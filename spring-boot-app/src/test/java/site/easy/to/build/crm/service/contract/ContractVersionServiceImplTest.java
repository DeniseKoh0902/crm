package site.easy.to.build.crm.service.contract;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.ContractApproval;
import site.easy.to.build.crm.entity.ContractVersion;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.repository.ContractApprovalRepository;
import site.easy.to.build.crm.repository.ContractRepository;
import site.easy.to.build.crm.repository.ContractVersionRepository;
import site.easy.to.build.crm.repository.CustomerRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Unit tests for contract versions, UC-18 (no database needed). */
class ContractVersionServiceImplTest {

    private static final int ID = 5;

    private ContractVersionRepository versions;
    private ContractRepository contracts;
    private ContractApprovalRepository approvals;
    private CustomerRepository customers;
    private ContractVersionServiceImpl service;
    private Contract contract;

    @BeforeEach
    void setUp() {
        versions = mock(ContractVersionRepository.class);
        doCallRealMethod().when(versions).saveIfChanged(any(), any(), any());
        contracts = mock(ContractRepository.class);
        approvals = mock(ContractApprovalRepository.class);
        customers = mock(CustomerRepository.class);
        service = new ContractVersionServiceImpl(versions, contracts, approvals, customers);

        // Version 1: 1000.00 for customer 7. Version 2, the current content: 1500.50 for customer 8.
        contract = contract("Support", "1000.00", customer(7, "Ana"));
        contract.setDescription("<p>Old &amp; short</p>");
        store(1);
        contract.setAmount(new BigDecimal("1500.50"));
        contract.setCustomer(customer(8, "Ben"));
        contract.setDescription("<p>New</p>");
        ContractVersion latest = store(2);
        when(versions.findFirstByContractIdOrderByVersionNumberDesc(ID)).thenReturn(latest);
        when(contracts.findByContractId(ID)).thenReturn(contract);
        when(customers.findByCustomerId(7)).thenReturn(customer(7, "Ana"));
    }

    @Test
    void theFirstVersionIsNumberOne() {
        when(versions.findFirstByContractIdOrderByVersionNumberDesc(ID)).thenReturn(null);

        versions.saveIfChanged(contract, "Created", "emma");

        assertThat(savedVersion()).extracting("versionNumber", "note", "createdBy").containsExactly(1, "Created", "emma");
    }

    @Test
    void theSameContentIsNotSavedTwice() {
        contract.setAmount(new BigDecimal("1500.5"));

        versions.saveIfChanged(contract, "Edited", "emma");

        verify(versions, never()).save(any());
    }

    @Test
    void compareMarksOnlyTheChangedFields() {
        assertThat(service.compare(ID, 1, 2)).filteredOn(VersionDifference::isChanged).containsExactly(
                new VersionDifference("Customer", "Ana (#7)", "Ben (#8)"),
                new VersionDifference("Amount (RM)", "1000.00", "1500.50"),
                new VersionDifference("Description", "Old & short", "New"));
    }

    @Test
    void compareNeedsTwoDifferentExistingVersions() {
        assertThatThrownBy(() -> service.compare(ID, 1, 1)).hasMessageContaining("two different");
        assertThatThrownBy(() -> service.compare(ID, 1, 9)).hasMessageContaining("Version 9 not found");
    }

    @ParameterizedTest
    @ValueSource(strings = {"draft", "rejected", "active"})
    void restorePutsTheContentBackAsANewVersionAndMakesADraft(String status) {
        contract.setStatus(status);

        service.restore(ID, 1);

        assertThat(contract.getAmount()).isEqualByComparingTo("1000");
        assertThat(contract.getCustomer().getCustomerId()).isEqualTo(7);
        assertThat(contract.getStatus()).isEqualTo("draft");
        assertThat(savedVersion()).extracting("versionNumber", "note").containsExactly(3, "Version 1 restored");
        verify(approvals, times(status.equals("draft") ? 0 : 1)).save(any(ContractApproval.class));
    }

    @Test
    void restoreKeepsTheCurrentCustomerIfTheOldOneIsGone() {
        when(customers.findByCustomerId(7)).thenReturn(null);

        service.restore(ID, 1);

        assertThat(contract.getCustomer().getCustomerId()).isEqualTo(8);
        assertThat(contract.getAmount()).isEqualByComparingTo("1000");
    }

    @ParameterizedTest
    @ValueSource(strings = {"pending-approval", "canceled", "archived"})
    void lockedContractsCannotBeRestored(String status) {
        contract.setStatus(status);

        assertThatThrownBy(() -> service.restore(ID, 1)).hasMessageContaining("current status");
        assertNothingSaved();
    }

    @Test
    void theCurrentContentCannotBeRestored() {
        assertThatThrownBy(() -> service.restore(ID, 2)).hasMessageContaining("already has the content");
        assertNothingSaved();
    }

    @Test
    void aVersionWithAPastDateCannotBeRestored() {
        contract.setStartDate(LocalDate.now().toString());
        store(1);
        contract.setStartDate(LocalDate.now().plusDays(3).toString());

        assertThatThrownBy(() -> service.restore(ID, 1)).hasMessageContaining("date has passed");
        assertNothingSaved();
    }

    private void assertNothingSaved() {
        verify(contracts, never()).save(any());
        verify(versions, never()).save(any());
        verify(approvals, never()).save(any());
    }

    private ContractVersion savedVersion() {
        ArgumentCaptor<ContractVersion> saved = ArgumentCaptor.forClass(ContractVersion.class);
        verify(versions).save(saved.capture());
        return saved.getValue();
    }

    private ContractVersion store(int number) {
        ContractVersion version = new ContractVersion(contract, number, "Edited", "emma", LocalDateTime.now());
        when(versions.findByContractIdAndVersionNumber(ID, number)).thenReturn(version);
        return version;
    }

    private static Contract contract(String subject, String amount, Customer customer) {
        Contract contract = new Contract();
        contract.setContractId(ID);
        contract.setSubject(subject);
        contract.setAmount(new BigDecimal(amount));
        contract.setCustomer(customer);
        contract.setStartDate(LocalDate.now().plusDays(1).toString());
        contract.setEndDate(LocalDate.now().plusYears(1).toString());
        return contract;
    }

    private static Customer customer(int id, String name) {
        Customer customer = new Customer();
        customer.setCustomerId(id);
        customer.setName(name);
        return customer;
    }
}
