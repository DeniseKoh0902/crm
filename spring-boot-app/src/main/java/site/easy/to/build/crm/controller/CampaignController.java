package site.easy.to.build.crm.controller;

import org.springframework.dao.DataAccessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import site.easy.to.build.crm.entity.Campaign;
import site.easy.to.build.crm.entity.CampaignStatus;
import site.easy.to.build.crm.service.campaign.*;
import site.easy.to.build.crm.service.segment.CustomerSegmentService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;
import site.easy.to.build.crm.util.AuthorizationUtil;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/** Module 5 pages: UC-21 Create Campaign from Template and UC-22 Target Audience by Segment. */
@Controller
@RequestMapping("/employee/campaigns")
public class CampaignController {

    private final CampaignService campaignService;
    private final CustomerSegmentService customerSegmentService;
    private final UserService userService;
    private final AuthenticationUtils authenticationUtils;

    public CampaignController(CampaignService campaignService, CustomerSegmentService customerSegmentService,
                              UserService userService, AuthenticationUtils authenticationUtils) {
        this.campaignService = campaignService;
        this.customerSegmentService = customerSegmentService;
        this.userService = userService;
        this.authenticationUtils = authenticationUtils;
    }

    @GetMapping
    public String showCampaigns(Model model, Authentication authentication) {
        if (isInactive(authentication)) {
            return "error/account-inactive";
        }
        model.addAttribute("campaigns", campaignService.findCampaigns(userId(authentication), isManager(authentication)));
        return "campaign/campaigns";
    }

    @GetMapping("/create")
    public String showCreateForm(Model model, Authentication authentication) {
        if (isInactive(authentication)) {
            return "error/account-inactive";
        }
        return showForm(model, new CampaignForm(), Map.of(), authentication);
    }

    @GetMapping("/{id}/edit")
    public String showEditForm(@PathVariable("id") int id, Model model, Authentication authentication,
                               RedirectAttributes redirectAttributes) {
        if (isInactive(authentication)) {
            return "error/account-inactive";
        }
        Campaign campaign = campaignService.findCampaign(id, userId(authentication), isManager(authentication));
        if (campaign.getStatus() != CampaignStatus.DRAFT) {
            redirectAttributes.addFlashAttribute("errorMessage", "Only a draft campaign can be edited.");
            return "redirect:/employee/campaigns";
        }
        return showForm(model, CampaignForm.of(campaign), Map.of(), authentication);
    }

    /** The recipient list only, loaded into the form when the employee chooses a segment. */
    @GetMapping("/recipients")
    public String showRecipients(@RequestParam int segmentId, Model model, Authentication authentication) {
        if (isInactive(authentication)) {
            return "error/account-inactive";
        }
        addRecipients(model, segmentId);
        return "campaign/recipients :: list";
    }

    @PostMapping("/preview")
    public String preview(@ModelAttribute("form") CampaignForm form, Model model, Authentication authentication) {
        if (isInactive(authentication)) {
            return "error/account-inactive";
        }
        Map<String, String> errors = Map.of();
        try {
            model.addAttribute("preview", campaignService.preview(form, userId(authentication), isManager(authentication)));
        } catch (CampaignValidationException e) {
            errors = e.getErrors();
        }
        return showForm(model, form, errors, authentication);
    }

    @PostMapping("/save")
    public String save(@ModelAttribute("form") CampaignForm form, Model model, Authentication authentication,
                       RedirectAttributes redirectAttributes) {
        if (isInactive(authentication)) {
            return "error/account-inactive";
        }
        try {
            campaignService.saveDraft(form, userId(authentication), isManager(authentication));
            redirectAttributes.addFlashAttribute("successMessage", "Campaign saved as draft");
        } catch (CampaignValidationException e) {
            return showForm(model, form, e.getErrors(), authentication);
        } catch (IllegalStateException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/employee/campaigns";
    }

    @ExceptionHandler(NoSuchElementException.class)
    public String notFound() {
        return "error/not-found";
    }

    @ExceptionHandler(AccessDeniedException.class)
    public String accessDenied() {
        return "error/access-denied";
    }

    private String showForm(Model model, CampaignForm form, Map<String, String> errors, Authentication authentication) {
        model.addAttribute("form", form);
        model.addAttribute("errors", errors);
        model.addAttribute("templates", campaignService.findTemplates(form.getId(), userId(authentication), isManager(authentication)));
        try {
            model.addAttribute("segments", customerSegmentService.findAll());
            model.addAttribute("counts", customerSegmentService.countCustomers());
            if (form.getSegmentId() != null) {
                addRecipients(model, form.getSegmentId());
            }
        } catch (DataAccessException e) {
            // Module 1's segment service failed (UC-22): keep the page and what the employee typed.
            model.addAttribute("segments", List.of());
            model.addAttribute("counts", Map.of());
            model.addAttribute("segmentsUnavailable", CampaignService.SEGMENTS_UNAVAILABLE);
        }
        return "campaign/campaign-form";
    }

    private void addRecipients(Model model, int segmentId) {
        if (customerSegmentService.findById(segmentId) != null) {
            model.addAttribute("recipients", campaignService.findRecipients(segmentId));
        }
    }

    private int userId(Authentication authentication) {
        return authenticationUtils.getLoggedInUserId(authentication);
    }

    private boolean isInactive(Authentication authentication) {
        return userService.findById(userId(authentication)).isInactiveUser();
    }

    private static boolean isManager(Authentication authentication) {
        return AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER");
    }
}
