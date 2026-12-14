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
import site.easy.to.build.crm.repository.LeadActionRepository;
import site.easy.to.build.crm.service.lead.LeadActionService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.pipeline.PipelineBoard;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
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

    private PipelineServiceImpl pipelineService;
    private Lead lead;

    @BeforeEach
    void setUp() {
        pipelineService = new PipelineServiceImpl(leadService, leadActionService, leadActionRepository);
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
        when(leadService.findByLeadId(7)).thenReturn(lead);

        pipelineService.moveLead(7, "QUALIFIED", 12, false);

        assertEquals(PipelineStage.QUALIFIED, lead.getPipelineStage());
        assertEquals("meeting-to-schedule", lead.getStatus());
        verify(leadService).save(lead);
        verify(leadActionService).save(argThat(action -> action.getLead() == lead
                && action.getTimestamp() != null
                && "Pipeline stage changed from NEW to QUALIFIED".equals(action.getAction())));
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
        when(leadService.findByLeadId(7)).thenReturn(lead);

        assertThrows(AccessDeniedException.class,
                () -> pipelineService.moveLead(7, "QUALIFIED", 99, false));

        verify(leadService, never()).save(any());
        verify(leadActionService, never()).save(any());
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
    void historyWriteFailureTriggersTransactionRollback() {
        when(leadService.findByLeadId(7)).thenReturn(lead);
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
}
