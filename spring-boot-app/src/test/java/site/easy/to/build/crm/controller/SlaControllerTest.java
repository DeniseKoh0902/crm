package site.easy.to.build.crm.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.service.ticket.SlaService;
import site.easy.to.build.crm.service.ticket.TicketService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/** Unit tests for the UC-12 pages (no database needed). */
class SlaControllerTest {

    private SlaService slaService;
    private User manager;
    private Authentication login;
    private SlaController controller;
    private RedirectAttributesModelMap redirect;

    @BeforeEach
    void setUp() {
        slaService = mock(SlaService.class);
        TicketService ticketService = mock(TicketService.class);
        AuthenticationUtils authenticationUtils = mock(AuthenticationUtils.class);
        UserService userService = mock(UserService.class);
        login = mock(Authentication.class);
        redirect = new RedirectAttributesModelMap();

        manager = new User();
        manager.setUsername("manager");
        manager.setStatus("active");
        when(authenticationUtils.getLoggedInUserId(login)).thenReturn(3);
        when(userService.findById(3)).thenReturn(manager);
        when(ticketService.findByTicketId(5)).thenReturn(new Ticket());

        controller = new SlaController(slaService, ticketService, authenticationUtils, userService);
    }

    @Test
    void inactiveAccountIsRejectedEverywhere() {
        manager.setStatus("inactive");

        assertThat(controller.showSettings(new ExtendedModelMap(), login)).isEqualTo("error/account-inactive");
        assertThat(controller.saveSettings(Map.of(), login, redirect)).isEqualTo("error/account-inactive");
        assertThat(controller.showEditDeadlineForm(5, new ExtendedModelMap(), login)).isEqualTo("error/account-inactive");
        assertThat(controller.editDeadline(5, "2026-01-16T09:15", login, redirect)).isEqualTo("error/account-inactive");
        verifyNoInteractions(slaService);
    }

    @Test
    void savedSettingsShowSuccess() {
        String view = controller.saveSettings(Map.of("low", "72"), login, redirect);

        assertThat(view).isEqualTo("redirect:/employee/ticket/manager/sla-settings");
        assertThat(flash("successMessage")).isEqualTo("SLA settings saved");
    }

    @Test
    void wrongHoursShowTheReasonAndKeepWhatWasTyped() {
        doThrow(new IllegalArgumentException("Wrong hours")).when(slaService).saveHours(any());

        controller.saveSettings(Map.of("low", "abc"), login, redirect);

        assertThat(flash("errorMessage")).isEqualTo("Wrong hours");
        assertThat(flash("hours")).isEqualTo(Map.of("low", "abc"));
        assertThat(flash("successMessage")).isNull();
    }

    @Test
    void savedDeadlineGoesToTicketPage() {
        String view = controller.editDeadline(5, "2026-01-16T09:15", login, redirect);

        verify(slaService).changeDeadline(5, "2026-01-16T09:15", "manager");
        assertThat(view).isEqualTo("redirect:/employee/ticket/show-ticket/5");
        assertThat(flash("successMessage")).isEqualTo("Deadline updated");
    }

    @Test
    void rejectedDeadlineShowsTheReason() {
        doThrow(new IllegalArgumentException("The deadline must be in the future."))
                .when(slaService).changeDeadline(anyInt(), any(), any());

        String view = controller.editDeadline(5, "2020-01-01T10:00", login, redirect);

        assertThat(view).isEqualTo("redirect:/employee/ticket/manager/edit-deadline/5");
        assertThat(flash("errorMessage")).isEqualTo("The deadline must be in the future.");
        assertThat(flash("deadline")).isEqualTo("2020-01-01T10:00");
    }

    @Test
    void unknownTicketShowsNotFound() {
        assertThat(controller.showEditDeadlineForm(99, new ExtendedModelMap(), login)).isEqualTo("error/not-found");
        assertThat(controller.editDeadline(99, "2026-01-16T09:15", login, redirect)).isEqualTo("error/not-found");
    }

    private Object flash(String name) {
        return redirect.getFlashAttributes().get(name);
    }
}
