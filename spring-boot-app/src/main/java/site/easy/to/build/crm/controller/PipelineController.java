package site.easy.to.build.crm.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import site.easy.to.build.crm.entity.Lead;
import site.easy.to.build.crm.entity.PipelineStage;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;
import site.easy.to.build.crm.util.AuthorizationUtil;

import java.util.*;

/** Module 2: the pipeline board (UC-6 Move Lead Through Stages). */
@Controller
public class PipelineController {

    private static final Logger log = LoggerFactory.getLogger(PipelineController.class);

    private final LeadService leadService;
    private final ContractService contractService;
    private final UserService userService;
    private final AuthenticationUtils authenticationUtils;

    public PipelineController(LeadService leadService, ContractService contractService, UserService userService,
                              AuthenticationUtils authenticationUtils) {
        this.leadService = leadService;
        this.contractService = contractService;
        this.userService = userService;
        this.authenticationUtils = authenticationUtils;
    }

    @GetMapping("/employee/pipeline")
    public String showBoard(@RequestParam(defaultValue = "1") String page, Model model, Authentication authentication) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        if (userService.findById(userId).isInactiveUser()) {
            return "error/account-inactive";
        }

        boolean manager = AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER");
        Page<Lead> leads = leadService.findPipelineLeads(userId, manager, toPageNumber(page));

        Map<PipelineStage, List<Lead>> columns = new LinkedHashMap<>();
        for (PipelineStage stage : PipelineStage.values()) {
            columns.put(stage, new ArrayList<>());
        }
        Set<Integer> linkedLeadIds = new HashSet<>();
        for (Lead lead : leads) {
            columns.get(lead.getPipelineStage()).add(lead);
            if (contractService.findByLeadId(lead.getLeadId()) != null) {
                linkedLeadIds.add(lead.getLeadId());
            }
        }

        model.addAttribute("columns", columns);
        model.addAttribute("linkedLeadIds", linkedLeadIds);
        model.addAttribute("openStages", Arrays.stream(PipelineStage.values()).filter(PipelineStage::isOpen).toList());
        model.addAttribute("page", leads.getNumber() + 1);
        model.addAttribute("totalPages", Math.max(1, leads.getTotalPages()));
        return "pipeline/board";
    }

    @PostMapping("/employee/pipeline/move")
    public String moveLead(@RequestParam int leadId, @RequestParam(required = false) String stage,
                           @RequestParam(defaultValue = "1") String page, Authentication authentication,
                           RedirectAttributes redirectAttributes) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        if (userService.findById(userId).isInactiveUser()) {
            return "error/account-inactive";
        }

        // The lead is not loaded here: moveStage must be the first to read it, with a lock
        try {
            leadService.moveStage(leadId, stage, userId, AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER"));
            redirectAttributes.addFlashAttribute("successMessage", "The lead is in the " + stage + " stage.");
        } catch (NoSuchElementException e) {
            return "error/not-found";
        } catch (AccessDeniedException e) {
            return "error/access-denied";
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        } catch (RuntimeException e) {
            log.error("Could not move lead {}", leadId, e);
            redirectAttributes.addFlashAttribute("errorMessage", "The stage could not be changed. Please try again.");
        }
        redirectAttributes.addAttribute("page", toPageNumber(page));
        return "redirect:/employee/pipeline";
    }

    // Text that is not a number means the first page. A number too big for an int means the last page.
    private int toPageNumber(String page) {
        try {
            return Integer.parseInt(page);
        } catch (NumberFormatException e) {
            return page.matches("\\d+") ? Integer.MAX_VALUE : 1;
        }
    }
}
