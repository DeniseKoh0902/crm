package site.easy.to.build.crm.controller;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import site.easy.to.build.crm.controller.dto.LeadOutcomeRequest;
import site.easy.to.build.crm.entity.PipelineStage;
import site.easy.to.build.crm.service.pipeline.PipelineBoard;
import site.easy.to.build.crm.service.pipeline.PipelineService;
import site.easy.to.build.crm.util.AuthenticationUtils;
import site.easy.to.build.crm.util.AuthorizationUtil;

import java.util.Arrays;
import java.util.List;

@Controller
@RequestMapping("/employee/pipeline")
public class PipelineController {
    private static final int PAGE_SIZE = 50;

    private final PipelineService pipelineService;
    private final AuthenticationUtils authenticationUtils;

    public PipelineController(PipelineService pipelineService, AuthenticationUtils authenticationUtils) {
        this.pipelineService = pipelineService;
        this.authenticationUtils = authenticationUtils;
    }

    @GetMapping
    public String showBoard(@RequestParam(defaultValue = "0") int page,
                            Authentication authentication,
                            Model model) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        boolean manager = AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER");
        int requestedPage = Math.max(page, 0);
        Pageable pageable = PageRequest.of(requestedPage, PAGE_SIZE,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("leadId")));
        PipelineBoard board = pipelineService.getPipelineBoard(userId, manager, pageable);
        Page<?> leadPage = board.page();
        if (leadPage.getTotalPages() > 0 && requestedPage >= leadPage.getTotalPages()) {
            requestedPage = leadPage.getTotalPages() - 1;
            pageable = PageRequest.of(requestedPage, PAGE_SIZE,
                    Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("leadId")));
            board = pipelineService.getPipelineBoard(userId, manager, pageable);
            leadPage = board.page();
        }
        model.addAttribute("stages", Arrays.asList(PipelineStage.values()));
        model.addAttribute("moveStages", Arrays.stream(PipelineStage.values())
                .filter(stage -> stage != PipelineStage.WON && stage != PipelineStage.LOST)
                .toList());
        model.addAttribute("outcomeStages", List.of(PipelineStage.WON, PipelineStage.LOST));
        model.addAttribute("leadsByStage", board.leadsByStage());
        model.addAttribute("contractLinkedLeadIds", board.contractLinkedLeadIds());
        model.addAttribute("currentPage", requestedPage);
        model.addAttribute("totalPages", leadPage.getTotalPages());
        model.addAttribute("hasPrevious", leadPage.hasPrevious());
        model.addAttribute("hasNext", leadPage.hasNext());
        return "pipeline/board";
    }

    @PostMapping("/move/{leadId}")
    public String moveLead(@PathVariable int leadId,
                           @RequestParam String stage,
                           @RequestParam(defaultValue = "0") int page,
                           Authentication authentication,
                           RedirectAttributes redirectAttributes) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        boolean manager = AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER");
        try {
            pipelineService.moveLead(leadId, stage, userId, manager);
            redirectAttributes.addFlashAttribute("successMessage", "Pipeline stage updated.");
        } catch (AccessDeniedException exception) {
            return "error/access-denied";
        } catch (IllegalArgumentException exception) {
            redirectAttributes.addFlashAttribute("errorMessage", exception.getMessage());
        }
        return "redirect:/employee/pipeline?page=" + Math.max(page, 0);
    }

    @PostMapping("/outcome/{leadId}")
    public String updateOutcome(@PathVariable int leadId,
                                @Validated @ModelAttribute LeadOutcomeRequest request,
                                BindingResult bindingResult,
                                Authentication authentication,
                                RedirectAttributes redirectAttributes) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        boolean manager = AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER");
        try {
            if (bindingResult.hasErrors()) {
                throw new IllegalArgumentException(bindingResult.getAllErrors().get(0).getDefaultMessage());
            }
            pipelineService.updateOutcome(leadId, request.getOutcome(), request.getLostReason(), userId, manager);
            redirectAttributes.addFlashAttribute("successMessage", "Lead outcome updated.");
        } catch (AccessDeniedException exception) {
            return "error/access-denied";
        } catch (IllegalArgumentException exception) {
            redirectAttributes.addFlashAttribute("errorMessage", exception.getMessage());
        }
        return "redirect:/employee/lead/show/" + leadId;
    }
}
