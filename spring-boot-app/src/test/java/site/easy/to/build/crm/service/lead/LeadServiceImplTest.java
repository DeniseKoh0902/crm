package site.easy.to.build.crm.service.lead;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import site.easy.to.build.crm.entity.*;
import site.easy.to.build.crm.repository.LeadActionRepository;
import site.easy.to.build.crm.repository.LeadRepository;
import site.easy.to.build.crm.service.contract.ContractService;

import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/** Unit tests for Module 2, UC-6, UC-6.1, UC-7 (when the score is recalculated), UC-8 and UC-9 Track Wins and Losses (no database needed). */
class LeadServiceImplTest {

    private static final int EMPLOYEE_ID = 2;

    private LeadRepository leadRepository;
    private LeadActionService leadActionService;
    private ContractService contractService;
    private LeadScoringService leadScoringService;
    private LeadServiceImpl service;
    private Lead lead;

    @BeforeEach
    void setUp() {
        leadRepository = mock(LeadRepository.class);
        leadActionService = mock(LeadActionService.class);
        contractService = mock(ContractService.class);
        leadScoringService = mock(LeadScoringService.class);
        service = new LeadServiceImpl(leadRepository, leadActionService, contractService, leadScoringService);

        User employee = new User();
        employee.setId(EMPLOYEE_ID);
        lead = new Lead();
        lead.setLeadId(10);
        lead.setEmployee(employee);
        lead.setPipelineStage(PipelineStage.QUALIFIED);
        when(leadRepository.findForUpdate(10)).thenReturn(lead);
    }

    // ---- UC-6 and UC-6.1 ----

    @Test
    void moveSavesStageAndOneHistoryEntry() {
        service.moveStage(10, "PROPOSAL", EMPLOYEE_ID, false);

        assertThat(lead.getPipelineStage()).isEqualTo(PipelineStage.PROPOSAL);
        verify(leadRepository).save(lead);
        LeadAction entry = savedEntry();
        assertThat(entry.getAction()).isEqualTo("Pipeline stage changed from QUALIFIED to PROPOSAL");
        assertThat(entry.getLead()).isSameAs(lead);
        assertThat(entry.getTimestamp()).isNotNull();
    }

    @Test
    void managerMayMoveAnyLead() {
        service.moveStage(10, "NEW", 1, true);

        assertThat(lead.getPipelineStage()).isEqualTo(PipelineStage.NEW);
    }

    @Test
    void moveToSameStageDoesNothing() {
        service.moveStage(10, "QUALIFIED", EMPLOYEE_ID, false);

        assertNothingSaved(PipelineStage.QUALIFIED);
    }

    @Test
    void movingOutOfLostClearsReason() {
        lead.setPipelineStage(PipelineStage.LOST);
        lead.setLostReason("Price too high");

        service.moveStage(10, "NEGOTIATION", EMPLOYEE_ID, false);

        assertThat(lead.getLostReason()).isNull();
        assertThat(savedEntry().getAction()).isEqualTo("Pipeline stage changed from LOST to NEGOTIATION");
    }

    @Test
    void moveUnknownLeadIsRefused() {
        assertThatThrownBy(() -> service.moveStage(99, "NEW", 1, true)).isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void moveByAnotherEmployeeIsDenied() {
        assertThatThrownBy(() -> service.moveStage(10, "PROPOSAL", 3, false)).isInstanceOf(AccessDeniedException.class);
        assertNothingSaved(PipelineStage.QUALIFIED);
    }

    @Test
    void moveOfUnassignedLeadIsDeniedForEmployees() {
        lead.setEmployee(null);

        assertThatThrownBy(() -> service.moveStage(10, "PROPOSAL", EMPLOYEE_ID, false)).isInstanceOf(AccessDeniedException.class);
        assertNothingSaved(PipelineStage.QUALIFIED);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "proposal", "CLOSED"})
    void moveRejectsUnknownStage(String stage) {
        assertThatThrownBy(() -> service.moveStage(10, stage, EMPLOYEE_ID, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid pipeline stage.");
        assertNothingSaved(PipelineStage.QUALIFIED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"WON", "LOST"})
    void moveRejectsWonAndLost(String stage) {
        assertThatThrownBy(() -> service.moveStage(10, stage, EMPLOYEE_ID, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Use the lead outcome controls to mark a lead as won or lost.");
        assertNothingSaved(PipelineStage.QUALIFIED);
    }

    @Test
    void moveRejectsLeadWithContract() {
        when(contractService.findByLeadId(10)).thenReturn(new Contract());

        assertThatThrownBy(() -> service.moveStage(10, "PROPOSAL", EMPLOYEE_ID, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A lead linked to a contract cannot change pipeline stage.");
        assertNothingSaved(PipelineStage.QUALIFIED);
    }

    @Test
    void historyFailureIsNotHidden() {
        doThrow(new DataIntegrityViolationException("no history")).when(leadActionService).save(any());

        // The exception must leave the method, because that is what makes Spring roll back the stage change
        assertThatThrownBy(() -> service.moveStage(10, "PROPOSAL", EMPLOYEE_ID, false))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ---- UC-9: won and lost ----

    @Test
    void markLostSavesTrimmedReasonAndOneHistoryEntry() {
        lead.setPipelineStage(PipelineStage.NEGOTIATION);

        service.markOutcome(10, "LOST", "  Price too high ", EMPLOYEE_ID, false);

        assertThat(lead.getPipelineStage()).isEqualTo(PipelineStage.LOST);
        assertThat(lead.getLostReason()).isEqualTo("Price too high");
        verify(leadRepository).save(lead);
        LeadAction entry = savedEntry();
        assertThat(entry.getAction()).isEqualTo("Outcome changed NEGOTIATION -> LOST; reason: Price too high");
        assertThat(entry.getLead()).isSameAs(lead);
        assertThat(entry.getTimestamp()).isNotNull();
    }

    @Test
    void markWonIgnoresTheReason() {
        service.markOutcome(10, "WON", "sent by mistake", 1, true);

        assertThat(lead.getPipelineStage()).isEqualTo(PipelineStage.WON);
        assertThat(lead.getLostReason()).isNull();
        verify(leadRepository).save(lead);
        assertThat(savedEntry().getAction()).isEqualTo("Outcome changed QUALIFIED -> WON");
    }

    @Test
    void lostLeadCanBecomeWonAndLosesItsReason() {
        lostBecause("Price too high");

        service.markOutcome(10, "WON", null, EMPLOYEE_ID, false);

        assertThat(lead.getPipelineStage()).isEqualTo(PipelineStage.WON);
        assertThat(lead.getLostReason()).isNull();
        assertThat(savedEntry().getAction()).isEqualTo("Outcome changed LOST -> WON");
    }

    @Test
    void wonLeadCanBecomeLost() {
        lead.setPipelineStage(PipelineStage.WON);

        service.markOutcome(10, "LOST", "Customer cancelled", EMPLOYEE_ID, false);

        assertThat(lead.getLostReason()).isEqualTo("Customer cancelled");
        assertThat(savedEntry().getAction()).isEqualTo("Outcome changed WON -> LOST; reason: Customer cancelled");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "won", "lost", "NEW", "CLOSED"})
    void outcomeMustBeWonOrLost(String outcome) {
        assertOutcomeRefused(outcome, "a reason", "Invalid lead outcome.");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\t\n"})
    void lostNeedsAReason(String reason) {
        assertOutcomeRefused("LOST", reason, "Please give a reason why the lead was lost.");
    }

    @Test
    void reasonOf201CharactersIsRefused() {
        assertOutcomeRefused("LOST", "x".repeat(201), "The lost reason cannot be longer than 200 characters.");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 200})
    void reasonOf1To200CharactersIsKeptInFullInTheHistory(int length) {
        lead.setPipelineStage(PipelineStage.NEGOTIATION); // the longest stage name
        String reason = "x".repeat(length);

        service.markOutcome(10, "LOST", " " + reason + " ", EMPLOYEE_ID, false);

        assertThat(lead.getLostReason()).isEqualTo(reason);
        assertThat(savedEntry().getAction()).isEqualTo("Outcome changed NEGOTIATION -> LOST; reason: " + reason);
    }

    @Test
    void newReasonOf200CharactersIsKeptInFullInTheHistory() {
        lostBecause("Price too high");
        String reason = "x".repeat(200);

        service.markOutcome(10, "LOST", reason, EMPLOYEE_ID, false);

        assertThat(lead.getLostReason()).isEqualTo(reason);
        verify(leadRepository).save(lead);
        assertThat(savedEntry().getAction()).isEqualTo("Lost reason updated: " + reason);
    }

    @Test
    void sameOutcomeAndReasonDoesNothing() {
        lostBecause("Price too high");
        service.markOutcome(10, "LOST", " Price too high ", EMPLOYEE_ID, false);
        assertNothingSaved(PipelineStage.LOST);

        lead.setPipelineStage(PipelineStage.WON);
        service.markOutcome(10, "WON", null, EMPLOYEE_ID, false);
        assertNothingSaved(PipelineStage.WON);
    }

    @Test
    void leadWithContractCannotBeLostButCanBeWon() {
        when(contractService.findByLeadId(10)).thenReturn(new Contract());
        assertOutcomeRefused("LOST", "Price too high", "A lead linked to a contract cannot be marked LOST.");

        service.markOutcome(10, "WON", null, EMPLOYEE_ID, false);
        assertThat(lead.getPipelineStage()).isEqualTo(PipelineStage.WON);
    }

    @Test
    void outcomeNeedsAnAssignedEmployeeOrAManager() {
        assertThatThrownBy(() -> service.markOutcome(10, "WON", null, 3, false)).isInstanceOf(AccessDeniedException.class);
        lead.setEmployee(null);
        assertThatThrownBy(() -> service.markOutcome(10, "WON", null, EMPLOYEE_ID, false)).isInstanceOf(AccessDeniedException.class);
        assertNothingSaved(PipelineStage.QUALIFIED);

        service.markOutcome(10, "WON", null, 1, true);
        assertThat(lead.getPipelineStage()).isEqualTo(PipelineStage.WON);
    }

    @Test
    void outcomeOfUnknownLeadIsRefused() {
        assertThatThrownBy(() -> service.markOutcome(99, "WON", null, 1, true)).isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void outcomeHistoryFailureIsNotHidden() {
        doThrow(new DataIntegrityViolationException("no history")).when(leadActionService).save(any());

        assertThatThrownBy(() -> service.markOutcome(10, "WON", null, EMPLOYEE_ID, false))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @CsvSource({"2,1,66.7", "1,0,100.0", "0,1,0.0", "1,1,50.0", "1,15,6.3"})
    void winRateIsWonDividedByAllClosedLeads(long won, long lost, String rate) {
        when(leadRepository.countByPipelineStage(PipelineStage.WON)).thenReturn(won);
        when(leadRepository.countByPipelineStage(PipelineStage.LOST)).thenReturn(lost);

        assertThat(service.winRate()).hasToString(rate);
    }

    @Test
    void winRateWithoutClosedLeadsIsNull() {
        assertThat(service.winRate()).isNull();
    }

    // ---- board pages ----

    @ParameterizedTest
    @CsvSource({"-5,0", "0,0", "1,0", "2,1", "3,1", "2147483647,1"})
    void boardPageStaysInsideTheRange(int asked, int shownIndex) {
        when(leadRepository.count()).thenReturn(51L);

        service.findPipelineLeads(1, true, asked);

        Pageable shown = managerPage();
        assertThat(shown.getPageNumber()).isEqualTo(shownIndex);
        assertThat(shown.getPageSize()).isEqualTo(50);
        assertThat(shown.getSort().toString()).isEqualTo("createdAt: DESC,leadId: DESC");
    }

    @ParameterizedTest
    @CsvSource({"0,0", "50,0", "51,1", "100,1", "101,2"})
    void lastBoardPageFollowsTheNumberOfLeads(long leads, int lastIndex) {
        when(leadRepository.count()).thenReturn(leads);

        service.findPipelineLeads(1, true, 1000);

        assertThat(managerPage().getPageNumber()).isEqualTo(lastIndex);
    }

    @Test
    void employeeBoardUsesOnlyAssignedLeads() {
        when(leadRepository.countByEmployeeId(EMPLOYEE_ID)).thenReturn(1L);
        Page<Lead> assigned = Page.empty();
        when(leadRepository.findPageByEmployeeId(eq(EMPLOYEE_ID), any())).thenReturn(assigned);

        assertThat(service.findPipelineLeads(EMPLOYEE_ID, false, 1)).isSameAs(assigned);
        verify(leadRepository, never()).findAll(any(Pageable.class));
    }

    // ---- UC-7: when the score is recalculated ----

    @Test
    void savingALeadRecalculatesTheScore() {
        when(leadRepository.save(lead)).thenReturn(lead);

        assertThat(service.save(lead)).isSameAs(lead);

        InOrder order = inOrder(leadRepository, leadScoringService);
        order.verify(leadRepository).save(lead);
        order.verify(leadScoringService).calculateScore(10);
    }

    // Uses the real LeadActionServiceImpl, because saving the history entry is what recalculates the score
    @Test
    void moveRecalculatesTheScoreOnce() {
        LeadActionService realActionService = new LeadActionServiceImpl(mock(LeadActionRepository.class), leadScoringService);
        service = new LeadServiceImpl(leadRepository, realActionService, contractService, leadScoringService);

        service.moveStage(10, "PROPOSAL", EMPLOYEE_ID, false);

        verify(leadScoringService, times(1)).calculateScore(10);
    }

    @Test
    void outcomeRecalculatesTheScoreOnce() {
        LeadActionService realActionService = new LeadActionServiceImpl(mock(LeadActionRepository.class), leadScoringService);
        service = new LeadServiceImpl(leadRepository, realActionService, contractService, leadScoringService);

        service.markOutcome(10, "LOST", "Price too high", EMPLOYEE_ID, false);

        verify(leadScoringService, times(1)).calculateScore(10);
    }

    // ---- moving leads to another customer (used by UC-3) ----

    @Test
    void moveToCustomerReturnsCount() {
        when(leadRepository.moveToCustomer(5, 6)).thenReturn(3);

        assertThat(service.moveToCustomer(5, 6)).isEqualTo(3);
        InOrder order = inOrder(leadRepository, leadScoringService);
        order.verify(leadRepository).moveToCustomer(5, 6);
        order.verify(leadScoringService).recalculateForCustomer(6);
    }

    @Test
    void moveToSameCustomerDoesNothing() {
        assertThat(service.moveToCustomer(5, 5)).isZero();
        verify(leadRepository, never()).moveToCustomer(anyInt(), anyInt());
        verifyNoInteractions(leadScoringService);
    }

    // ---- UC-8 ----

    private Contract wonLead() {
        lead.setPipelineStage(PipelineStage.WON);
        lead.setName("Website project");
        lead.setCustomer(new Customer());
        when(leadRepository.findByLeadId(10)).thenReturn(lead);
        when(contractService.save(any())).thenAnswer(call -> call.getArgument(0));
        return new Contract();
    }

    @Test
    void prepareFillsInSubjectCustomerAndLead() {
        wonLead();

        Contract contract = service.prepareContract(10, EMPLOYEE_ID, false);

        assertThat(contract.getContractId()).isZero();
        assertThat(contract.getSubject()).isEqualTo("Website project");
        assertThat(contract.getCustomer()).isSameAs(lead.getCustomer());
        assertThat(contract.getLead()).isSameAs(lead);
        assertThat(contract.getStatus()).isEqualTo("draft");
        assertThat(contract.getAmount()).isNull();
        verify(contractService, never()).save(any());
    }

    @Test
    void convertSavesOneDraftForTheLeadsCustomer() {
        Contract contract = wonLead();
        contract.setCustomer(new Customer()); // another customer, sent by the browser

        assertThat(service.convertToContract(10, contract, EMPLOYEE_ID, false)).isSameAs(contract);

        assertThat(contract.getCustomer()).isSameAs(lead.getCustomer());
        assertThat(contract.getLead()).isSameAs(lead);
        assertThat(contract.getStatus()).isEqualTo("draft");
        assertThat(lead.getPipelineStage()).isEqualTo(PipelineStage.WON);
        // The lock must come first, otherwise two people could both see "no contract yet"
        InOrder order = inOrder(leadRepository, contractService);
        order.verify(leadRepository).findForUpdate(10);
        order.verify(contractService).findByLeadId(10);
        order.verify(contractService).save(contract);
        verify(leadRepository, never()).findByLeadId(anyInt());
    }

    @Test
    void managerMayConvertAnyLead() {
        Contract contract = wonLead();
        lead.setEmployee(null);

        assertThat(service.convertToContract(10, contract, 1, true)).isSameAs(contract);
    }

    @Test
    void aLeadWithAContractGivesThatContract() {
        Contract contract = wonLead();
        Contract existing = new Contract();
        when(contractService.findByLeadId(10)).thenReturn(existing);

        assertThat(service.prepareContract(10, EMPLOYEE_ID, false)).isSameAs(existing);
        assertThat(service.convertToContract(10, contract, EMPLOYEE_ID, false)).isSameAs(existing);
        verify(contractService, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = PipelineStage.class, names = "WON", mode = EnumSource.Mode.EXCLUDE)
    void onlyAWonLeadCanBeConverted(PipelineStage stage) {
        Contract contract = wonLead();
        lead.setPipelineStage(stage);

        assertNotConverted(contract, "Only a won lead can be converted to a contract.");
    }

    @Test
    void aLeadWithoutCustomerCannotBeConverted() {
        Contract contract = wonLead();
        lead.setCustomer(null);

        assertNotConverted(contract, "This lead has no customer, so it cannot be converted.");
    }

    @Test
    void convertChecksTheLeadAndTheUserFirst() {
        Contract contract = wonLead();
        lead.setPipelineStage(PipelineStage.NEW);

        assertThatThrownBy(() -> service.prepareContract(10, 3, false)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.convertToContract(10, contract, 3, false)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.prepareContract(99, 1, true)).isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> service.convertToContract(99, contract, 1, true)).isInstanceOf(NoSuchElementException.class);
        verify(contractService, never()).save(any());
    }

    @Test
    void aLeadWithAContractCannotBeDeleted() {
        when(contractService.findByLeadId(10)).thenReturn(new Contract());

        assertThatThrownBy(() -> service.delete(lead)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A lead linked to a contract cannot be deleted.");
        verify(leadRepository, never()).delete(any());
    }

    @Test
    void aLeadWithoutAContractIsLockedAndDeleted() {
        service.delete(lead);

        InOrder order = inOrder(leadRepository, contractService);
        order.verify(leadRepository).findForUpdate(10);
        order.verify(contractService).findByLeadId(10);
        order.verify(leadRepository).delete(lead);
    }

    private void assertNotConverted(Contract contract, String message) {
        assertThatThrownBy(() -> service.prepareContract(10, EMPLOYEE_ID, false))
                .isInstanceOf(IllegalArgumentException.class).hasMessage(message);
        assertThatThrownBy(() -> service.convertToContract(10, contract, EMPLOYEE_ID, false))
                .isInstanceOf(IllegalArgumentException.class).hasMessage(message);
        verify(contractService, never()).save(any());
    }

    // ---- helpers ----

    private void lostBecause(String reason) {
        lead.setPipelineStage(PipelineStage.LOST);
        lead.setLostReason(reason);
    }

    private void assertOutcomeRefused(String outcome, String reason, String message) {
        assertThatThrownBy(() -> service.markOutcome(10, outcome, reason, EMPLOYEE_ID, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(message);
        assertNothingSaved(PipelineStage.QUALIFIED);
        assertThat(lead.getLostReason()).isNull();
    }

    private Pageable managerPage() {
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(leadRepository).findAll(pageable.capture());
        return pageable.getValue();
    }

    private LeadAction savedEntry() {
        ArgumentCaptor<LeadAction> entry = ArgumentCaptor.forClass(LeadAction.class);
        verify(leadActionService, times(1)).save(entry.capture());
        return entry.getValue();
    }

    private void assertNothingSaved(PipelineStage stage) {
        assertThat(lead.getPipelineStage()).isEqualTo(stage);
        verify(leadRepository, never()).save(any());
        verify(leadActionService, never()).save(any());
    }
}
