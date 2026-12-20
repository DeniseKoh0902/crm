package site.easy.to.build.crm.service.lead.scoring;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.aop.framework.ProxyFactory;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.repository.CustomerRepository;
import site.easy.to.build.crm.repository.LeadActionRepository;
import site.easy.to.build.crm.repository.LeadRepository;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.customer.CustomerServiceImpl;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomerScoreRefreshTransactionTest {
    private static final int CUSTOMER_ID = 43;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 15, 12, 0);

    @Test
    void successfulCustomerUpdateRefreshesAllAssociatedLeadScoresInPages() {
        Fixture fixture = new Fixture(2);
        fixture.leads.get(0).setStatus("scheduled");
        fixture.leads.get(1).setStatus("assign-to-sales");

        fixture.customerService().save(fixture.updatedCustomer());

        assertEquals(70, fixture.state.scores.get(1));
        assertEquals(50, fixture.state.scores.get(2));
        assertEquals("new phone", fixture.state.customer.getPhone());
        assertEquals(1, fixture.transactionManager.getCommitCount());
        assertEquals(0, fixture.transactionManager.getRollbackCount());
    }

    @Test
    void scoreRefreshFailureRollsBackCustomerUpdate() {
        Fixture fixture = new Fixture(1);
        fixture.throwOnActionTimestampForLeadId = 1;

        assertThrows(IllegalStateException.class,
                () -> fixture.customerService().save(fixture.updatedCustomer()));

        assertEquals("old phone", fixture.state.customer.getPhone());
        assertEquals("old@example.test", fixture.state.customer.getEmail());
        assertEquals(Map.of(1, 5), fixture.state.scores);
        assertEquals(1, fixture.transactionManager.getRollbackCount());
        assertEquals(0, fixture.transactionManager.getCommitCount());
    }

    @Test
    void failureOnLaterPageRollsBackEarlierLeadScoresAndCustomerUpdate() {
        Fixture fixture = new Fixture(101);
        fixture.throwOnActionTimestampForLeadId = 101;

        assertThrows(IllegalStateException.class,
                () -> fixture.customerService().save(fixture.updatedCustomer()));

        assertEquals("old phone", fixture.state.customer.getPhone());
        assertEquals(101, fixture.state.scores.size());
        assertTrueAllScoresEqual(fixture.state.scores, 5);
        assertEquals(1, fixture.transactionManager.getRollbackCount());
        assertEquals(0, fixture.transactionManager.getCommitCount());
    }

    private void assertTrueAllScoresEqual(Map<Integer, Integer> scores, int expected) {
        for (int score : scores.values()) {
            assertEquals(expected, score);
        }
    }

    private static class Fixture {
        private final TransactionalState state = new TransactionalState();
        private final CustomerRepository customerRepository = mock(CustomerRepository.class);
        private final LeadRepository leadRepository = mock(LeadRepository.class);
        private final LeadActionRepository leadActionRepository = mock(LeadActionRepository.class);
        private final EntityManager entityManager = mock(EntityManager.class);
        private final List<Lead> leads = new ArrayList<>();
        private final RollbackTrackingTransactionManager transactionManager =
                new RollbackTrackingTransactionManager(state);
        private int throwOnActionTimestampForLeadId = -1;

        private Fixture(int leadCount) {
            Customer original = new Customer();
            original.setCustomerId(CUSTOMER_ID);
            original.setPhone("old phone");
            original.setEmail("old@example.test");
            state.customer = original;

            for (int id = 1; id <= leadCount; id++) {
                Lead lead = new Lead();
                lead.setLeadId(id);
                lead.setStatus("scheduled");
                lead.setLeadScore(5);
                lead.setCustomer(original);
                leads.add(lead);
                state.scores.put(id, 5);
            }

            when(customerRepository.findByCustomerId(CUSTOMER_ID)).thenAnswer(invocation -> state.customer);
            when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> {
                Customer saved = invocation.getArgument(0);
                state.customer = saved;
                for (Lead lead : leads) {
                    lead.setCustomer(saved);
                }
                return saved;
            });
            when(leadRepository.findByCustomerCustomerId(eq(CUSTOMER_ID), any(Pageable.class)))
                    .thenAnswer(invocation -> {
                        Pageable pageable = invocation.getArgument(1);
                        int start = (int) pageable.getOffset();
                        int end = Math.min(start + pageable.getPageSize(), leads.size());
                        List<Lead> page = start >= end ? List.of() : leads.subList(start, end);
                        return new PageImpl<>(page, pageable, leads.size());
                    });
            when(leadRepository.save(any(Lead.class))).thenAnswer(invocation -> {
                Lead saved = invocation.getArgument(0);
                state.scores.put(saved.getLeadId(), saved.getLeadScore());
                return saved;
            });
            when(leadActionRepository.findMostRecentTimestampByLeadId(anyInt())).thenAnswer(invocation -> {
                int leadId = invocation.getArgument(0);
                if (leadId == throwOnActionTimestampForLeadId) {
                    throw new IllegalStateException("action query failed");
                }
                return null;
            });
        }

        private Customer updatedCustomer() {
            Customer updated = new Customer();
            updated.setCustomerId(CUSTOMER_ID);
            updated.setPhone("new phone");
            updated.setEmail("new@example.test");
            return updated;
        }

        private CustomerService customerService() {
            LeadScoringServiceImpl scoringService = new LeadScoringServiceImpl(
                    leadRepository,
                    leadActionRepository,
                    Clock.fixed(NOW.atZone(ZoneId.of("Asia/Kuala_Lumpur")).toInstant(),
                            ZoneId.of("Asia/Kuala_Lumpur")),
                    entityManager);
            CustomerServiceImpl target = new CustomerServiceImpl(customerRepository, scoringService);
            ProxyFactory proxyFactory = new ProxyFactory(target);
            proxyFactory.setInterfaces(CustomerService.class);
            proxyFactory.addAdvice(new TransactionInterceptor(
                    transactionManager, new AnnotationTransactionAttributeSource()));
            return (CustomerService) proxyFactory.getProxy();
        }
    }

    private static class TransactionalState {
        private Customer customer;
        private final Map<Integer, Integer> scores = new HashMap<>();
    }

    private static class RollbackTrackingTransactionManager extends AbstractPlatformTransactionManager {
        private final TransactionalState state;
        private final java.util.concurrent.atomic.AtomicInteger rollbackCount = new java.util.concurrent.atomic.AtomicInteger();
        private final java.util.concurrent.atomic.AtomicInteger commitCount = new java.util.concurrent.atomic.AtomicInteger();
        private Customer originalCustomer;
        private Map<Integer, Integer> originalScores;

        private RollbackTrackingTransactionManager(TransactionalState state) {
            this.state = state;
        }

        @Override
        protected Object doGetTransaction() {
            return state;
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            originalCustomer = state.customer;
            originalScores = new HashMap<>(state.scores);
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            commitCount.incrementAndGet();
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            state.customer = originalCustomer;
            state.scores.clear();
            state.scores.putAll(originalScores);
            rollbackCount.incrementAndGet();
        }

        private int getRollbackCount() {
            return rollbackCount.get();
        }

        private int getCommitCount() {
            return commitCount.get();
        }
    }
}
