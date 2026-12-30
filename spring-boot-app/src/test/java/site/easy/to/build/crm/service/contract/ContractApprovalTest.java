package site.easy.to.build.crm.service.contract;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.ContractApproval;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.repository.ContractApprovalRepository;
import site.easy.to.build.crm.repository.ContractRepository;
import site.easy.to.build.crm.service.user.UserService;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Unit tests for the contract approval rules of ContractServiceImpl (no database needed). */
class ContractApprovalTest {

    private static final int ID = 5;
    private static final int EMPLOYEE = 1;
    private static final int MANAGER = 2;

    private ContractRepository contracts;
    private ContractApprovalRepository approvals;
    private ContractServiceImpl service;
    private Contract contract;

    @BeforeEach
    void setUp() {
        contracts = mock(ContractRepository.class);
        approvals = mock(ContractApprovalRepository.class);
        UserService users = mock(UserService.class);
        when(users.findById(EMPLOYEE)).thenReturn(user("employee"));
        when(users.findById(MANAGER)).thenReturn(user("manager"));

        contract = new Contract();
        contract.setContractId(ID);
        contract.setSubject("Support 2027");
        contract.setCustomer(new Customer());
        contract.setAmount(new BigDecimal("1200.00"));
        contract.setStartDate(LocalDate.now().plusDays(1).toString());
        contract.setEndDate(LocalDate.now().plusYears(1).toString());
        when(contracts.findByContractId(ID)).thenReturn(contract);
        when(contracts.changeStatus(anyInt(), anyString(), anyString())).thenReturn(1);
        when(contracts.save(any())).thenAnswer(call -> call.getArgument(0));

        service = new ContractServiceImpl(contracts, approvals, users);
    }

    @Test
    void newContractIsADraft() {
        assertThat(new Contract().getStatus()).isEqualTo("draft");
    }

    @ParameterizedTest
    @ValueSource(strings = {"draft", "rejected"})
    void submitSendsTheContractToTheManagers(String from) {
        contract.setStatus(from);

        service.submitForApproval(ID, EMPLOYEE);

        verify(contracts).changeStatus(ID, from, "pending-approval");
        assertHistory(from, "pending-approval", "employee", null);
    }

    @Test
    void submitListsEveryProblem() {
        contract.setSubject(" ");
        contract.setCustomer(null);
        contract.setAmount(BigDecimal.ZERO);
        contract.setStartDate(null);
        contract.setEndDate(LocalDate.now().toString());

        assertThatThrownBy(() -> service.submitForApproval(ID, EMPLOYEE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("subject").hasMessageContaining("customer").hasMessageContaining("amount")
                .hasMessageContaining("start date").hasMessageContaining("end date must be in the future");
        assertNothingChanged();
    }

    @Test
    void submitNeedsTheEndAfterTheStart() {
        contract.setEndDate(contract.getStartDate());

        assertThatThrownBy(() -> service.submitForApproval(ID, EMPLOYEE)).hasMessageContaining("after the start date");
        assertNothingChanged();
    }

    @Test
    void approveMakesTheContractActive() {
        contract.setStatus("pending-approval");

        service.approveContract(ID, MANAGER);

        verify(contracts).changeStatus(ID, "pending-approval", "active");
        assertHistory("pending-approval", "active", "manager", null);
    }

    @Test
    void approveIsRefusedOnceTheEndDateHasPassed() {
        contract.setStatus("pending-approval");
        contract.setEndDate(LocalDate.now().minusDays(1).toString());

        assertThatThrownBy(() -> service.approveContract(ID, MANAGER)).hasMessageContaining("end date has passed");
        assertNothingChanged();
    }

    @ParameterizedTest
    @ValueSource(strings = {"draft", "rejected", "active", "expired", "canceled", "archived"})
    void onlyPendingContractsCanBeDecided(String status) {
        contract.setStatus(status);

        assertThatThrownBy(() -> service.approveContract(ID, MANAGER)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.rejectContract(ID, MANAGER, "No")).isInstanceOf(IllegalArgumentException.class);
        assertNothingChanged();
    }

    @Test
    void rejectSavesTheReason() {
        contract.setStatus("pending-approval");

        service.rejectContract(ID, MANAGER, "  Amount too high ");

        verify(contracts).changeStatus(ID, "pending-approval", "rejected");
        assertHistory("pending-approval", "rejected", "manager", "Amount too high");
    }

    @Test
    void rejectNeedsAReasonOfAtMost500Characters() {
        contract.setStatus("pending-approval");

        assertThatThrownBy(() -> service.rejectContract(ID, MANAGER, " ")).hasMessageContaining("reason");
        assertThatThrownBy(() -> service.rejectContract(ID, MANAGER, "x".repeat(501))).hasMessageContaining("500");
        assertNothingChanged();
    }

    @Test
    void twoManagersCannotBothDecide() {
        contract.setStatus("pending-approval");
        when(contracts.changeStatus(anyInt(), anyString(), anyString())).thenReturn(0);

        assertThatThrownBy(() -> service.approveContract(ID, MANAGER)).hasMessageContaining("Somebody else");
        verify(approvals, never()).save(any());
    }

    @ParameterizedTest
    @CsvSource({"draft,draft", "rejected,rejected", "active,draft", "expired,draft"})
    void editingAnApprovedContractNeedsANewApproval(String before, String after) {
        contract.setStatus(before);
        Contract edited = new Contract();
        edited.setContractId(ID);
        edited.setStatus("active");

        assertThat(service.saveEdited(edited, EMPLOYEE).getStatus()).isEqualTo(after);
        verify(approvals, times(before.equals(after) ? 0 : 1)).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"pending-approval", "canceled", "archived"})
    void lockedContractsCannotBeEdited(String status) {
        contract.setStatus(status);

        assertThat(service.isEditable(status)).isFalse();
        assertThatThrownBy(() -> service.saveEdited(contract, EMPLOYEE)).hasMessageContaining("cannot be edited");
        assertNothingChanged();
    }

    @Test
    void closeCannotBeUsedToSkipTheApproval() {
        assertThatThrownBy(() -> service.closeContract(ID, "active", EMPLOYEE)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.closeContract(ID, "pending-approval", EMPLOYEE)).isInstanceOf(IllegalArgumentException.class);
        assertNothingChanged();

        service.closeContract(ID, "canceled", EMPLOYEE);
        verify(contracts).changeStatus(ID, "draft", "canceled");
    }

    private void assertHistory(String from, String to, String by, String reason) {
        ArgumentCaptor<ContractApproval> saved = ArgumentCaptor.forClass(ContractApproval.class);
        verify(approvals).save(saved.capture());
        assertThat(saved.getValue()).extracting("contractId", "oldStatus", "newStatus", "changedBy", "reason")
                .containsExactly(ID, from, to, by, reason);
    }

    private void assertNothingChanged() {
        verify(contracts, never()).changeStatus(anyInt(), any(), any());
        verify(contracts, never()).save(any());
        verify(approvals, never()).save(any());
    }

    private static User user(String name) {
        User user = new User();
        user.setUsername(name);
        return user;
    }
}
