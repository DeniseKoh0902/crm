package site.easy.to.build.crm.service.contract;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.ContractApproval;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.repository.ContractApprovalRepository;
import site.easy.to.build.crm.repository.ContractRepository;
import site.easy.to.build.crm.repository.ContractVersionRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Unit tests for the contract approval rules (no database needed). */
class ContractApprovalServiceImplTest {

    private static final int ID = 5;

    private ContractRepository contracts;
    private ContractApprovalRepository approvals;
    private ContractVersionRepository versions;
    private ContractApprovalServiceImpl service;
    private Contract contract;

    @BeforeEach
    void setUp() {
        contracts = mock(ContractRepository.class);
        approvals = mock(ContractApprovalRepository.class);
        versions = mock(ContractVersionRepository.class);
        logIn("emma");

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

        service = new ContractApprovalServiceImpl(contracts, approvals, versions);
    }

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void newContractIsADraft() {
        assertThat(new Contract().getStatus()).isEqualTo("draft");
    }

    @ParameterizedTest
    @ValueSource(strings = {"draft", "rejected"})
    void submitSendsTheContractToTheManagers(String from) {
        contract.setStatus(from);

        service.submit(ID);

        verify(contracts).changeStatus(ID, from, "pending-approval");
        assertHistory(from, "pending-approval", "emma", null);
    }

    @Test
    void submitListsEveryProblem() {
        contract.setSubject(" ");
        contract.setCustomer(null);
        contract.setAmount(BigDecimal.ZERO);
        contract.setStartDate(null);
        contract.setEndDate(LocalDate.now().toString());

        assertThatThrownBy(() -> service.submit(ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("subject").hasMessageContaining("customer").hasMessageContaining("amount")
                .hasMessageContaining("start date").hasMessageContaining("end date must be in the future");
        assertNothingChanged();
    }

    @Test
    void submitNeedsTheEndAfterTheStart() {
        contract.setEndDate(contract.getStartDate());

        assertThatThrownBy(() -> service.submit(ID)).hasMessageContaining("after the start date");
        assertNothingChanged();
    }

    @Test
    void approveMakesTheContractActive() {
        contract.setStatus("pending-approval");

        service.decide(ID, true, null);

        verify(contracts).changeStatus(ID, "pending-approval", "active");
        assertHistory("pending-approval", "active", "emma", null);
    }

    @Test
    void approveIsRefusedOnceTheEndDateHasPassed() {
        contract.setStatus("pending-approval");
        contract.setEndDate(LocalDate.now().minusDays(1).toString());

        assertThatThrownBy(() -> service.decide(ID, true, null)).hasMessageContaining("end date has passed");
        assertNothingChanged();
    }

    @ParameterizedTest
    @ValueSource(strings = {"draft", "rejected", "active", "expired", "canceled", "archived"})
    void onlyPendingContractsCanBeDecided(String status) {
        contract.setStatus(status);

        assertThatThrownBy(() -> service.decide(ID, true, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.decide(ID, false, "No")).isInstanceOf(IllegalArgumentException.class);
        assertNothingChanged();
    }

    @Test
    void rejectSavesTheReason() {
        contract.setStatus("pending-approval");

        service.decide(ID, false, "  Amount too high ");

        verify(contracts).changeStatus(ID, "pending-approval", "rejected");
        assertHistory("pending-approval", "rejected", "emma", "Amount too high");
    }

    @Test
    void rejectNeedsAReasonOfAtMost500Characters() {
        contract.setStatus("pending-approval");

        assertThatThrownBy(() -> service.decide(ID, false, " ")).hasMessageContaining("reason");
        assertThatThrownBy(() -> service.decide(ID, false, "x".repeat(501))).hasMessageContaining("500");
        assertNothingChanged();
    }

    @Test
    void twoManagersCannotBothDecide() {
        contract.setStatus("pending-approval");
        when(contracts.changeStatus(anyInt(), anyString(), anyString())).thenReturn(0);

        assertThatThrownBy(() -> service.decide(ID, true, null)).hasMessageContaining("Somebody else");
        verify(approvals, never()).save(any());
    }

    @ParameterizedTest
    @CsvSource({"draft,draft", "rejected,rejected", "active,draft", "expired,draft"})
    void editingAnApprovedContractNeedsANewApproval(String before, String after) {
        contract.setStatus(before);
        Contract edited = new Contract();
        edited.setContractId(ID);
        edited.setStatus("active");

        assertThat(service.saveEdited(edited).getStatus()).isEqualTo(after);
        verify(approvals, times(before.equals(after) ? 0 : 1)).save(any());
        verify(versions).saveIfChanged(contract, "Before an edit", "System");
        verify(versions).saveIfChanged(edited, "Edited", "emma");
    }

    @ParameterizedTest
    @ValueSource(strings = {"pending-approval", "canceled", "archived"})
    void lockedContractsCannotBeEdited(String status) {
        contract.setStatus(status);

        assertThat(service.isEditable(status)).isFalse();
        assertThatThrownBy(() -> service.saveEdited(contract)).hasMessageContaining("cannot be edited");
        assertNothingChanged();
    }

    @Test
    void closeCannotBeUsedToSkipTheApproval() {
        assertThatThrownBy(() -> service.close(ID, "active")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.close(ID, "pending-approval")).isInstanceOf(IllegalArgumentException.class);
        assertNothingChanged();

        service.close(ID, "canceled");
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

    private static void logIn(String username) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(username, null, List.of()));
    }
}
