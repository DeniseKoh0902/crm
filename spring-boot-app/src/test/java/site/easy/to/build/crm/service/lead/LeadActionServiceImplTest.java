package site.easy.to.build.crm.service.lead;

import org.junit.jupiter.api.Test;
import site.easy.to.build.crm.entity.LeadAction;
import site.easy.to.build.crm.repository.LeadActionRepository;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Unit test for Module 2, UC-6.1 Record Stage History (no database needed). */
class LeadActionServiceImplTest {

    @Test
    void historyIsOrderedByTimeThenId() {
        LeadActionRepository repository = mock(LeadActionRepository.class);
        List<LeadAction> rows = List.of(new LeadAction(), new LeadAction());
        when(repository.findByLeadLeadIdOrderByTimestampAscIdAsc(10)).thenReturn(rows);

        assertThat(new LeadActionServiceImpl(repository).history(10)).isSameAs(rows);
    }
}
