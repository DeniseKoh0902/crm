package site.easy.to.build.crm.service.audit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import site.easy.to.build.crm.entity.AuditLog;
import site.easy.to.build.crm.repository.AuditLogRepository;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Unit tests for Module 1, UC-5 Audit User Activity (no database needed). */
class AuditLogServiceImplTest {

    private AuditLogRepository repository;
    private AuditLogServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(AuditLogRepository.class);
        service = new AuditLogServiceImpl(repository);
    }

    @Test
    void recordSavesTrimmedEntryWithTime() {
        service.record("  denise ", " CREATE_CUSTOMER ", " Customer #1 ", "Ali, Kuala Lumpur");

        ArgumentCaptor<AuditLog> saved = ArgumentCaptor.forClass(AuditLog.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("denise");
        assertThat(saved.getValue().getAction()).isEqualTo("CREATE_CUSTOMER");
        assertThat(saved.getValue().getTarget()).isEqualTo("Customer #1");
        assertThat(saved.getValue().getCreatedAt()).isNotNull();
    }

    @Test
    void recordRejectsMissingUserOrAction() {
        assertThatThrownBy(() -> service.record(" ", "LOGIN", null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.record("denise", null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void recordCutsDetailsLongerThan500Characters() {
        service.record("denise", "LOGIN", null, "x".repeat(600));

        ArgumentCaptor<AuditLog> saved = ArgumentCaptor.forClass(AuditLog.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getDetails()).hasSize(500);
    }

    @Test
    void recordWithAuthenticationUsesLoginName() {
        service.record(new UsernamePasswordAuthenticationToken("manager1", "pw"), "LOGOUT", "-", null);

        ArgumentCaptor<AuditLog> saved = ArgumentCaptor.forClass(AuditLog.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("manager1");
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchReturnsRepositoryResultsNewestFirst() {
        List<AuditLog> rows = List.of(new AuditLog());
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(rows));

        List<AuditLog> result = service.search(new AuditFilter("denise", "LOGIN", null, null, null));

        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAll(any(Specification.class), page.capture());
        assertThat(result).isEqualTo(rows);
        assertThat(page.getValue().getPageSize()).isEqualTo(50);
        assertThat(page.getValue().getSort().getOrderFor("createdAt").isDescending()).isTrue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchRejectsEndDateBeforeStartDate() {
        AuditFilter filter = new AuditFilter(null, null, LocalDate.of(2026, 12, 31), LocalDate.of(2026, 1, 1), null);

        assertThatThrownBy(() -> service.search(filter))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("End date must be on or after the start date.");
        verify(repository, never()).findAll(any(Specification.class), any(Pageable.class));
    }
}
