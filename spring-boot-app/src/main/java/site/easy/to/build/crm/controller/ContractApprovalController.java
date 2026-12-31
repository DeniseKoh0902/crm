package site.easy.to.build.crm.controller;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import site.easy.to.build.crm.entity.Contract;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.service.contract.ContractApprovalService;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;
import site.easy.to.build.crm.util.AuthorizationUtil;

/** Module 4, UC-16 Submit Contract for Approval and UC-17 Approve or Reject Contract. */
@Controller
@RequestMapping("/employee/contract")
public class ContractApprovalController {

    private final ContractApprovalService contractApprovalService;
    private final ContractService contractService;
    private final AuthenticationUtils authenticationUtils;
    private final UserService userService;

    public ContractApprovalController(ContractApprovalService contractApprovalService, ContractService contractService,
                                      AuthenticationUtils authenticationUtils, UserService userService) {
        this.contractApprovalService = contractApprovalService;
        this.contractService = contractService;
        this.authenticationUtils = authenticationUtils;
        this.userService = userService;
    }

    @PostMapping("/submit/{id}")
    public String submitForApproval(@PathVariable("id") int id, Authentication authentication, RedirectAttributes redirectAttributes) {
        return changeStatus(id, authentication, redirectAttributes, "Contract sent for approval",
                () -> contractApprovalService.submit(id));
    }

    @PostMapping("/close/{id}")
    public String closeContract(@PathVariable("id") int id, @RequestParam("newStatus") String newStatus,
                                Authentication authentication, RedirectAttributes redirectAttributes) {
        return changeStatus(id, authentication, redirectAttributes, "Contract closed",
                () -> contractApprovalService.close(id, newStatus));
    }

    @GetMapping("/manager/pending-approval")
    public String showPendingApproval(Model model) {
        model.addAttribute("contracts", contractApprovalService.findPendingApproval());
        model.addAttribute("listTitle", "Contracts waiting for approval");
        return "contract/contracts";
    }

    // Managers only: SecurityConfig protects every URL that contains /manager/
    @PostMapping("/manager/approve/{id}")
    public String approveContract(@PathVariable("id") int id, Authentication authentication, RedirectAttributes redirectAttributes) {
        return changeStatus(id, authentication, redirectAttributes, "Contract approved",
                () -> contractApprovalService.decide(id, true, null));
    }

    @PostMapping("/manager/reject/{id}")
    public String rejectContract(@PathVariable("id") int id, @RequestParam(value = "reason", required = false) String reason,
                                 Authentication authentication, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("reason", reason);
        return changeStatus(id, authentication, redirectAttributes, "Contract rejected",
                () -> contractApprovalService.decide(id, false, reason));
    }

    /** Checks who is asking, makes the change and returns to the contract page. */
    private String changeStatus(int id, Authentication authentication, RedirectAttributes redirectAttributes,
                                String successMessage, Runnable change) {
        Contract contract = contractService.findByContractId(id);
        if (contract == null) {
            return "error/not-found";
        }
        User loggedInUser = userService.findById(authenticationUtils.getLoggedInUserId(authentication));
        if (loggedInUser.isInactiveUser()) {
            return "error/account-inactive";
        }
        if (!AuthorizationUtil.checkIfUserAuthorized(contract.getUser(), loggedInUser) && !AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
            return "error/access-denied";
        }
        try {
            change.run();
            redirectAttributes.addFlashAttribute("successMessage", successMessage);
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/employee/contract/show-details/" + id;
    }
}
