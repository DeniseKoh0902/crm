package site.easy.to.build.crm.controller;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import site.easy.to.build.crm.entity.Ticket;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.service.ticket.SlaService;
import site.easy.to.build.crm.service.ticket.TicketService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** Module 3, UC-12 Set SLA Deadline. SecurityConfig allows URLs with /manager/ for managers only. */
@Controller
@RequestMapping("/employee/ticket/manager")
public class SlaController {

    /** The format that the browser's date and time picker needs. */
    private static final DateTimeFormatter PICKER_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

    private final SlaService slaService;
    private final TicketService ticketService;
    private final AuthenticationUtils authenticationUtils;
    private final UserService userService;

    public SlaController(SlaService slaService, TicketService ticketService, AuthenticationUtils authenticationUtils, UserService userService) {
        this.slaService = slaService;
        this.ticketService = ticketService;
        this.authenticationUtils = authenticationUtils;
        this.userService = userService;
    }

    @GetMapping("/sla-settings")
    public String showSettings(Model model, Authentication authentication) {
        if (loggedInUser(authentication).isInactiveUser()) {
            return "error/account-inactive";
        }
        model.addAttribute("priorities", SlaService.PRIORITIES);
        // After an error, "hours" already holds what the manager typed
        if (!model.containsAttribute("hours")) {
            model.addAttribute("hours", slaService.getHours());
        }
        return "ticket/sla-settings";
    }

    @PostMapping("/sla-settings")
    public String saveSettings(@RequestParam Map<String, String> formParams, Authentication authentication,
                               RedirectAttributes redirectAttributes) {
        if (loggedInUser(authentication).isInactiveUser()) {
            return "error/account-inactive";
        }
        try {
            slaService.saveHours(formParams);
            redirectAttributes.addFlashAttribute("successMessage", "SLA settings saved");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            redirectAttributes.addFlashAttribute("hours", formParams);
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("errorMessage", "The SLA settings could not be saved. Please try again.");
            redirectAttributes.addFlashAttribute("hours", formParams);
        }
        return "redirect:/employee/ticket/manager/sla-settings";
    }

    @GetMapping("/edit-deadline/{id}")
    public String showEditDeadlineForm(@PathVariable("id") int id, Model model, Authentication authentication) {
        if (loggedInUser(authentication).isInactiveUser()) {
            return "error/account-inactive";
        }
        Ticket ticket = ticketService.findByTicketId(id);
        if (ticket == null) {
            return "error/not-found";
        }

        boolean finished = slaService.isFinished(ticket);
        if (finished) {
            model.addAttribute("errorMessage", SlaService.FINISHED_MESSAGE);
        }
        // After an error, "deadline" already holds what the manager chose
        if (!model.containsAttribute("deadline")) {
            LocalDateTime deadline = slaService.getDeadline(id);
            model.addAttribute("deadline", deadline == null ? "" : PICKER_FORMAT.format(deadline));
        }
        model.addAttribute("ticket", ticket);
        model.addAttribute("finished", finished);
        model.addAttribute("deadlineText", slaService.getDeadlineText(ticket));
        return "ticket/edit-deadline";
    }

    @PostMapping("/edit-deadline/{id}")
    public String editDeadline(@PathVariable("id") int id, @RequestParam(value = "deadline", required = false) String deadline,
                               Authentication authentication, RedirectAttributes redirectAttributes) {
        User manager = loggedInUser(authentication);
        if (manager.isInactiveUser()) {
            return "error/account-inactive";
        }
        if (ticketService.findByTicketId(id) == null) {
            return "error/not-found";
        }

        try {
            slaService.changeDeadline(id, deadline, manager.getUsername());
        } catch (IllegalArgumentException e) {
            return backToEditDeadline(id, e.getMessage(), deadline, redirectAttributes);
        } catch (RuntimeException e) {
            return backToEditDeadline(id, "The deadline could not be saved. Please try again.", deadline, redirectAttributes);
        }
        redirectAttributes.addFlashAttribute("successMessage", "Deadline updated");
        return "redirect:/employee/ticket/show-ticket/" + id;
    }

    private String backToEditDeadline(int id, String errorMessage, String deadline, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("errorMessage", errorMessage);
        redirectAttributes.addFlashAttribute("deadline", deadline);
        return "redirect:/employee/ticket/manager/edit-deadline/" + id;
    }

    private User loggedInUser(Authentication authentication) {
        return userService.findById(authenticationUtils.getLoggedInUserId(authentication));
    }
}
