package site.easy.to.build.crm.service.pipeline;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.LeadAction;
import site.easy.to.build.crm.entity.PipelineStage;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.repository.LeadActionRepository;
import site.easy.to.build.crm.repository.LeadRepository;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.lead.LeadActionService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.pipeline.PipelineBoard;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PipelineServiceImplTest {
    @Mock
    private LeadService leadService;
    @Mock
    private LeadActionService leadActionService;
    @Mock
    private LeadActionRepository leadActionRepository;
    @Mock
    private LeadRepository leadRepository;
    @Mock
    private ContractService contractService;

    private PipelineServiceImpl pipelineService;
    private Lead lead;

    @BeforeEach
    void setUp() {
        pipelineService = new PipelineServiceImpl(
                leadService, leadActionService, leadActionRepository, leadRepository, contractService);
        lead = new Lead();
        lead.setLeadId(7);
        lead.setStatus("meeting-to-schedule");
        lead.setPipelineStage(PipelineStage.NEW);
        User employee = new User();
        employee.setId(12);
        lead.setEmployee(employee);
    }

    @Test
    void newLeadStartsInNewPipelineStage() {
        assertEquals(PipelineStage.NEW, new Lead().getPipelineStage());
    }

    @Test
    void movingToValidStageSavesStageAndHistoryWithoutChangingExistingStatus() {
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);

        pipelineService.moveLead(7, "QUALIFIED", 12, false);

        assertEquals(PipelineStage.QUALIFIED, lead.getPipelineStage());
        assertEquals("meeting-to-schedule", lead.getStatus());
        verify(leadService).save(lead);
        verify(leadActionService).save(argThat(action -> action.getLead() == lead
                && action.getTimestamp() != null
                && "Pipeline stage changed from NEW to QUALIFIED".equals(action.getAction())));
    }

    @Test
    void dedicatedWonOutcomePreservesLegacyStatusAndWritesHistory() {
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);

        pipelineService.updateOutcome(7, PipelineStage.WON, null, 12, false);

        assertEquals(PipelineStage.WON, lead.getPipelineStage());
        assertEquals("meeting-to-schedule", lead.getStatus());
        verify(leadService).save(lead);
        verify(leadActionService).save(argThat(action ->
                "Outcome changed NEW -> WON".equals(action.getAction())));
        verify(leadRepository).findByLeadIdForUpdate(7);
    }

    @Test
    void lostOutcomeTrimsAndPersistsReasonInLeadAndHistory() {
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);

        pipelineService.updateOutcome(7, PipelineStage.LOST, "  Budget not approved  ", 12, false);

        assertEquals(PipelineStage.LOST, lead.getPipelineStage());
        assertEquals("Budget not approved", lead.getLostReason());
        assertEquals("meeting-to-schedule", lead.getStatus());
        verify(leadActionService).save(argThat(action ->
                "Outcome changed NEW -> LOST; reason: Budget not approved".equals(action.getAction())));
    }

    @Test
    void qualifiedLeadCanBeMarkedLostWithReason() {
        lead.setPipelineStage(PipelineStage.QUALIFIED);
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);

        pipelineService.updateOutcome(7, PipelineStage.LOST, "Budget not approved", 12, false);

        assertEquals(PipelineStage.LOST, lead.getPipelineStage());
        assertEquals("Budget not approved", lead.getLostReason());
        assertEquals("meeting-to-schedule", lead.getStatus());
        verify(leadActionService).save(argThat(action ->
                "Outcome changed QUALIFIED -> LOST; reason: Budget not approved".equals(action.getAction())));
    }

    @Test
    void wonLeadCanBeMarkedLostWhenNoContractIsLinked() {
        lead.setPipelineStage(PipelineStage.WON);
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);
        when(contractService.findByLeadId(7)).thenReturn(null);

        pipelineService.updateOutcome(7, PipelineStage.LOST, "Customer selected another vendor", 12, false);

        assertEquals(PipelineStage.LOST, lead.getPipelineStage());
        assertEquals("Customer selected another vendor", lead.getLostReason());
        assertEquals("meeting-to-schedule", lead.getStatus());
        verify(contractService).findByLeadId(7);
        verify(leadActionService).save(argThat(action ->
                "Outcome changed WON -> LOST; reason: Customer selected another vendor".equals(action.getAction())));
    }

    @Test
    void lostOutcomeRejectsMissingBlankAndOverlengthReasons() {
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);

        assertThrows(IllegalArgumentException.class,
                () -> pipelineService.updateOutcome(7, PipelineStage.LOST, null, 12, false));
        assertThrows(IllegalArgumentException.class,
                () -> pipelineService.updateOutcome(7, PipelineStage.LOST, "   ", 12, false));
        assertThrows(IllegalArgumentException.class,
                () -> pipelineService.updateOutcome(7, PipelineStage.LOST, "x".repeat(201), 12, false));

        verify(leadService, never()).save(any());
        verify(leadActionService, never()).save(any());
    }

    @Test
    void movingOutOfLostClearsCurrentReasonAndRetainsStageHistory() {
        lead.setPipelineStage(PipelineStage.LOST);
        lead.setLostReason("Budget not approved");
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);

        pipelineService.moveLead(7, "QUALIFIED", 12, false);

        assertEquals(PipelineStage.QUALIFIED, lead.getPipelineStage());
        assertNull(lead.getLostReason());
        verify(leadActionService).save(argThat(action ->
                "Pipeline stage changed from LOST to QUALIFIED".equals(action.getAction())));
    }

    @Test
    void genericStageMovementCannotSetWonOrLost() {
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);

        assertThrows(IllegalArgumentException.class, () -> pipelineService.moveLead(7, "WON", 12, false));
        assertThrows(IllegalArgumentException.class, () -> pipelineService.moveLead(7, "LOST", 12, false));

        verify(leadService, never()).save(any());
        verify(leadActionService, never()).save(any());
    }

    @Test
    void linkedContractPreventsMovingLeadAwayFromWon() {
        lead.setPipelineStage(PipelineStage.WON);
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);
        when(contractService.hasContractForLead(7)).thenReturn(true);
        when(contractService.findByLeadId(7)).thenReturn(new Contract());

        assertThrows(IllegalArgumentException.class,
                () -> pipelineService.moveLead(7, "QUALIFIED", 12, false));
        assertThrows(IllegalArgumentException.class,
                () -> pipelineService.updateOutcome(7, PipelineStage.LOST, "Reason", 12, false));

        verify(leadService, never()).save(any());
    }

    @Test
    void linkedContractPreventsWonLeadFromBeingMarkedLost() {
        lead.setPipelineStage(PipelineStage.WON);
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);
        when(contractService.findByLeadId(7)).thenReturn(new Contract());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> pipelineService.updateOutcome(7, PipelineStage.LOST, "Reason", 12, false));

        assertEquals("A lead linked to a contract cannot be marked LOST.", exception.getMessage());
        verify(leadService, never()).save(any());
        verify(leadActionService, never()).save(any());
    }

    @Test
    void employeeCannotUpdateOutcomeOnAnotherEmployeesLead() {
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);

        assertThrows(AccessDeniedException.class,
                () -> pipelineService.updateOutcome(7, PipelineStage.WON, null, 99, false));

        verify(leadService, never()).save(any());
        verify(leadActionService, never()).save(any());
    }

    @Test
    void managerCanUpdateOutcomeOnUnassignedLead() {
        lead.setEmployee(null);
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);

        pipelineService.updateOutcome(7, PipelineStage.WON, null, 500, true);

        assertEquals(PipelineStage.WON, lead.getPipelineStage());
        verify(leadService).save(lead);
    }

    @Test
    void invalidStageIsRejectedBeforeAnyPersistence() {
        assertThrows(IllegalArgumentException.class,
                () -> pipelineService.moveLead(7, "NOT_A_STAGE", 12, false));

        verify(leadService, never()).save(any());
        verify(leadActionService, never()).save(any());
    }

    @Test
    void employeeCannotMoveAnotherEmployeesLead() {
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);

        assertThrows(AccessDeniedException.class,
                () -> pipelineService.moveLead(7, "QUALIFIED", 99, false));

        verify(leadService, never()).save(any());
        verify(leadActionService, never()).save(any());
    }

    @Test
    void employeeCanAccessAssignedLead() {
        when(leadService.findByLeadId(7)).thenReturn(lead);

        assertEquals(PipelineStage.NEW, pipelineService.getPipelineStage(7, 12, false));
    }

    @Test
    void employeeCannotAccessAnotherEmployeesLead() {
        when(leadService.findByLeadId(7)).thenReturn(lead);

        assertThrows(AccessDeniedException.class,
                () -> pipelineService.getPipelineStage(7, 99, false));
    }

    @Test
    void managerCanAccessUnassignedLead() {
        lead.setEmployee(null);
        when(leadService.findByLeadId(7)).thenReturn(lead);

        assertEquals(PipelineStage.NEW, pipelineService.getPipelineStage(7, 500, true));
    }

    @Test
    void employeeBoardContainsOnlyAssignedLeadsAndEveryStage() {
        Pageable pageable = PageRequest.of(0, 50);
        when(leadService.findAssignedLeads(12, pageable))
                .thenReturn(new PageImpl<>(List.of(lead), pageable, 1));

        PipelineBoard result = pipelineService.getPipelineBoard(12, false, pageable);

        assertEquals(PipelineStage.values().length, result.leadsByStage().size());
        assertEquals(List.of(lead), result.leadsByStage().get(PipelineStage.NEW));
        assertTrue(result.leadsByStage().get(PipelineStage.WON).isEmpty());
        assertEquals(1, result.page().getTotalElements());
        verify(leadService).findAssignedLeads(12, pageable);
        verify(leadService, never()).findAll(any(Pageable.class));
    }

    @Test
    void managerBoardIncludesLeadsAcrossEmployeesAndUsesBoundedPage() {
        User otherEmployee = new User();
        otherEmployee.setId(99);
        lead.setEmployee(otherEmployee);
        Pageable pageable = PageRequest.of(1, 50);
        when(leadService.findAll(pageable)).thenReturn(new PageImpl<>(List.of(lead), pageable, 51));

        PipelineBoard result = pipelineService.getPipelineBoard(500, true, pageable);

        assertEquals(List.of(lead), result.leadsByStage().get(PipelineStage.NEW));
        assertEquals(51, result.page().getTotalElements());
        verify(leadService).findAll(pageable);
        verify(leadService, never()).findAssignedLeads(anyInt(), any(Pageable.class));
    }

    @Test
    void stageHistoryUsesChronologicalRepositoryOrderAndExcludesOtherLeadActions() {
        LeadAction earlier = stageAction("Pipeline stage changed from NEW to QUALIFIED",
                LocalDateTime.of(2026, 1, 1, 10, 0));
        LeadAction unrelated = stageAction("The lead's phone changes", LocalDateTime.of(2026, 1, 1, 10, 1));
        LeadAction later = stageAction("Pipeline stage changed from QUALIFIED to PROPOSAL",
                LocalDateTime.of(2026, 1, 1, 10, 2));
        when(leadService.findByLeadId(7)).thenReturn(lead);
        when(leadActionRepository.findByLead_LeadIdOrderByTimestampAscIdAsc(7))
                .thenReturn(List.of(earlier, unrelated, later));

        List<LeadAction> history = pipelineService.getStageHistory(7, 12, false);

        assertEquals(List.of(earlier, later), history);
        verify(leadActionRepository).findByLead_LeadIdOrderByTimestampAscIdAsc(7);
    }

    @Test
    void stageHistoryIncludesOutcomeAndLostReasonEvents() {
        LeadAction stage = stageAction("Pipeline stage changed from NEW to QUALIFIED",
                LocalDateTime.of(2026, 1, 1, 10, 0));
        LeadAction lost = stageAction("Outcome changed QUALIFIED -> LOST; reason: Budget",
                LocalDateTime.of(2026, 1, 1, 10, 1));
        LeadAction unrelated = stageAction("The lead's phone changes", LocalDateTime.of(2026, 1, 1, 10, 2));
        LeadAction reasonUpdate = stageAction("Lost reason updated: Budget revised",
                LocalDateTime.of(2026, 1, 1, 10, 3));
        when(leadService.findByLeadId(7)).thenReturn(lead);
        when(leadActionRepository.findByLead_LeadIdOrderByTimestampAscIdAsc(7))
                .thenReturn(List.of(stage, lost, unrelated, reasonUpdate));

        List<LeadAction> history = pipelineService.getStageHistory(7, 12, false);

        assertEquals(List.of(stage, lost, reasonUpdate), history);
    }

    @Test
    void historyWriteFailureTriggersTransactionRollback() {
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);
        doThrow(new IllegalStateException("history unavailable"))
                .when(leadActionService).save(any(LeadAction.class));
        RollbackTrackingTransactionManager transactionManager = new RollbackTrackingTransactionManager();
        ProxyFactory proxyFactory = new ProxyFactory(pipelineService);
        proxyFactory.setInterfaces(PipelineService.class);
        proxyFactory.addAdvice(new TransactionInterceptor(
                transactionManager, new AnnotationTransactionAttributeSource()));
        PipelineService transactionalPipelineService = (PipelineService) proxyFactory.getProxy();

        assertThrows(IllegalStateException.class,
                () -> transactionalPipelineService.moveLead(7, "QUALIFIED", 12, false));
        assertEquals(1, transactionManager.getRollbackCount());
        assertEquals(0, transactionManager.getCommitCount());
    }

    private LeadAction stageAction(String text, LocalDateTime timestamp) {
        LeadAction action = new LeadAction();
        action.setLead(lead);
        action.setAction(text);
        action.setTimestamp(timestamp);
        return action;
    }

    private static class RollbackTrackingTransactionManager extends AbstractPlatformTransactionManager {
        private final AtomicInteger rollbackCount = new AtomicInteger();
        private final AtomicInteger commitCount = new AtomicInteger();

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            // No external resource is needed to verify the transaction interceptor outcome.
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            commitCount.incrementAndGet();
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            rollbackCount.incrementAndGet();
        }

        int getRollbackCount() {
            return rollbackCount.get();
        }

        int getCommitCount() {
            return commitCount.get();
        }
    }

    // ---- Contract-linked lead rules (Phase 4.5; sales-pipeline-parity.md CL-1, CL-2, CL-8) ----

    @Test
    void legacyContractLinkedLeadCannotBeMovedT5a() {
        lead.setPipelineStage(PipelineStage.NEW);
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);
        when(contractService.hasContractForLead(7)).thenReturn(true);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> pipelineService.moveLead(7, "QUALIFIED", 12, false));

        assertEquals("A lead linked to a contract cannot change pipeline stage.", exception.getMessage());
        assertEquals(PipelineStage.NEW, lead.getPipelineStage());
        verify(leadService, never()).save(any());
        verify(leadActionService, never()).save(any());
    }

    @Test
    void convertedWonLeadCannotBeMovedT5b() {
        lead.setPipelineStage(PipelineStage.WON);
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);
        when(contractService.hasContractForLead(7)).thenReturn(true);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> pipelineService.moveLead(7, "NEGOTIATION", 12, false));

        assertEquals("A lead linked to a contract cannot change pipeline stage.", exception.getMessage());
        assertEquals(PipelineStage.WON, lead.getPipelineStage());
        verify(leadService, never()).save(any());
        verify(leadActionService, never()).save(any());
    }

    @Test
    void currentStageRequestForContractLinkedLeadIsANoOpT5c() {
        lead.setPipelineStage(PipelineStage.PROPOSAL);
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);

        pipelineService.moveLead(7, "PROPOSAL", 12, false);

        assertEquals(PipelineStage.PROPOSAL, lead.getPipelineStage());
        verify(contractService, never()).hasContractForLead(anyInt());
        verify(leadService, never()).save(any());
        verify(leadActionService, never()).save(any());
    }

    @Test
    void legacyContractLinkedLeadCannotBeMarkedLostT9a() {
        lead.setPipelineStage(PipelineStage.NEW);
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);
        when(contractService.findByLeadId(7)).thenReturn(new Contract());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> pipelineService.updateOutcome(7, PipelineStage.LOST, "No budget", 12, false));

        assertEquals("A lead linked to a contract cannot be marked LOST.", exception.getMessage());
        assertEquals(PipelineStage.NEW, lead.getPipelineStage());
        assertNull(lead.getLostReason());
        verify(leadService, never()).save(any());
        verify(leadActionService, never()).save(any());
    }

    @Test
    void contractLinkedLeadInAnyOpenStageCannotBeMarkedLostT9d() {
        for (PipelineStage stage : List.of(PipelineStage.QUALIFIED, PipelineStage.PROPOSAL, PipelineStage.NEGOTIATION)) {
            lead.setPipelineStage(stage);
            when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);
            when(contractService.findByLeadId(7)).thenReturn(new Contract());

            assertThrows(IllegalArgumentException.class,
                    () -> pipelineService.updateOutcome(7, PipelineStage.LOST, "No budget", 12, false));
            assertEquals(stage, lead.getPipelineStage());
        }
        verify(leadService, never()).save(any());
        verify(leadActionService, never()).save(any());
    }

    @Test
    void markingLegacyContractLinkedLeadWonIsUnchangedPendingDecisionG7T9c() {
        // CL-8 is OPEN (decision G7). This test records the current behaviour so that any change is deliberate.
        lead.setPipelineStage(PipelineStage.NEW);
        when(leadRepository.findByLeadIdForUpdate(7)).thenReturn(lead);

        pipelineService.updateOutcome(7, PipelineStage.WON, null, 12, false);

        assertEquals(PipelineStage.WON, lead.getPipelineStage());
        verify(leadActionService).save(argThat(action -> "Outcome changed NEW -> WON".equals(action.getAction())));
    }

    @Test
    void boardReportsWhichVisibleLeadsAreContractLinked() {
        Lead linked = new Lead();
        linked.setLeadId(7);
        linked.setPipelineStage(PipelineStage.WON);
        Lead ordinary = new Lead();
        ordinary.setLeadId(8);
        ordinary.setPipelineStage(PipelineStage.NEW);
        Pageable pageable = PageRequest.of(0, 50);
        when(leadService.findAll(pageable)).thenReturn(new PageImpl<>(List.of(linked, ordinary), pageable, 2));
        when(contractService.hasContractForLead(7)).thenReturn(true);
        when(contractService.hasContractForLead(8)).thenReturn(false);

        PipelineBoard board = pipelineService.getPipelineBoard(1, true, pageable);

        assertEquals(Set.of(7), board.contractLinkedLeadIds());
        assertEquals(List.of(linked), board.leadsByStage().get(PipelineStage.WON));
        assertEquals(List.of(ordinary), board.leadsByStage().get(PipelineStage.NEW));
    }
}
