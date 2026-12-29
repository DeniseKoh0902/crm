package site.easy.to.build.crm.service.lead;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.LeadAction;
import site.easy.to.build.crm.repository.LeadActionRepository;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Unit tests for Module 2, UC-6.1 Record Stage History and UC-7 Score Leads (no database needed). */
class LeadActionServiceImplTest {

    @Test
    void historyIsOrderedByTimeThenId() {
        LeadActionRepository repository = mock(LeadActionRepository.class);
        List<LeadAction> rows = List.of(new LeadAction(), new LeadAction());
        when(repository.findByLeadLeadIdOrderByTimestampAscIdAsc(10)).thenReturn(rows);

        assertThat(new LeadActionServiceImpl(repository, mock(LeadScoringService.class)).history(10)).isSameAs(rows);
    }

    @Test
    void savingAnActionRecalculatesTheScore() {
        LeadActionRepository repository = mock(LeadActionRepository.class);
        LeadScoringService scoringService = mock(LeadScoringService.class);
        Lead lead = new Lead();
        lead.setLeadId(10);
        LeadAction action = new LeadAction("Called the customer", null, lead);

        new LeadActionServiceImpl(repository, scoringService).save(action);

        InOrder order = inOrder(repository, scoringService);
        order.verify(repository).save(action);
        order.verify(scoringService).calculateScore(10);
    }
}
