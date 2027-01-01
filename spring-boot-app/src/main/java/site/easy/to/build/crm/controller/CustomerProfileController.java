package site.easy.to.build.crm.controller;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import site.easy.to.build.crm.entity.*;
import site.easy.to.build.crm.google.model.gmail.Attachment;
import site.easy.to.build.crm.service.audit.AuditLogService;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.customer.CustomerLoginInfoService;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.file.FileService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.ticket.SurveyService;
import site.easy.to.build.crm.service.ticket.TicketService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Objects;

@Controller
@RequestMapping("/customer")
public class CustomerProfileController {
    private final CustomerService customerService;
    private final AuthenticationUtils authenticationUtils;
    private final CustomerLoginInfoService customerLoginInfoService;
    private final UserService userService;
    private final TicketService ticketService;
    private final ContractService contractService;
    private final LeadService leadService;
    private final FileService fileService;
    private final AuditLogService auditLogService;
    private final SurveyService surveyService;
    public CustomerProfileController(CustomerService customerService, AuthenticationUtils authenticationUtils, CustomerLoginInfoService customerLoginInfoService, UserService userService, TicketService ticketService, ContractService contractService, LeadService leadService, FileService fileService, AuditLogService auditLogService, SurveyService surveyService) {
        this.customerService = customerService;
        this.authenticationUtils = authenticationUtils;
        this.customerLoginInfoService = customerLoginInfoService;
        this.userService = userService;
        this.ticketService = ticketService;
        this.contractService = contractService;
        this.leadService = leadService;
        this.fileService = fileService;
        this.auditLogService = auditLogService;
        this.surveyService = surveyService;
    }

    @GetMapping("/profile")
    public String showProfileInfo(Model model, Authentication authentication) {
        Customer customer;
        try {
            int customerId = authenticationUtils.getLoggedInUserId(authentication);
            CustomerLoginInfo customerLoginInfo = customerLoginInfoService.findById(customerId);
            customer = customerService.findByEmail(customerLoginInfo.getEmail());
        } catch (RuntimeException e) {
            return "error/not-found";
        }
        model.addAttribute("customer", customer);
        model.addAttribute("settingsTab", false);
        return "customer-profile";
    }

    @PostMapping("/profile/update")
    @Transactional
    public String updateUser(@ModelAttribute("customer") @Validated(Customer.CustomerUpdateValidationGroupInclusion.class) Customer customer,
                             BindingResult bindingResult, Authentication authentication, @RequestParam("userId") int userId, Model model) {

        if(bindingResult.hasErrors()) {
            int customerId = authenticationUtils.getLoggedInUserId(authentication);
            CustomerLoginInfo customerLoginInfo = customerLoginInfoService.findById(customerId);
            Customer currentCustomer = customerService.findByEmail(customerLoginInfo.getEmail());
            customer.setCustomerId(currentCustomer.getCustomerId());
            customer.setUser(currentCustomer.getUser());
            customer.setCustomerLoginInfo(customerLoginInfo);

            model.addAttribute("settingsTab", true);
            return "customer-profile";
        }

        int customerId = authenticationUtils.getLoggedInUserId(authentication);
        User user = userService.findById(userId);

        CustomerLoginInfo customerLoginInfo = customerLoginInfoService.findById(customerId);
        if(user == null || !Objects.equals(customerLoginInfo.getCustomer().getUser().getId(), user.getId())) {
            return "error/400";
        }

        customer.setCustomerLoginInfo(customerLoginInfo);
        customer.setEmail(customerLoginInfo.getEmail());
        customer.setUser(user);
        Customer savedCustomer = customerService.save(customer);
        auditLogService.record(authentication, "UPDATE_CUSTOMER", "Customer #" + savedCustomer.getCustomerId(),
                savedCustomer.getName() + ", " + savedCustomer.getEmail());
        return "redirect:/customer/profile";
    }

    @GetMapping("/my-tickets")
    public String showMyTickets(Model model, Authentication authentication){
        int customerId = authenticationUtils.getLoggedInUserId(authentication);
        CustomerLoginInfo customerLoginInfo = customerLoginInfoService.findById(customerId);
        Customer customer = customerService.findByEmail(customerLoginInfo.getEmail());
        List<Ticket> tickets = ticketService.findCustomerTickets(customer.getCustomerId());

        model.addAttribute("tickets", tickets);
        return "customer-info/my-tickets";
    }

    @GetMapping("/my-leads")
    public String showMyLeads(Model model, Authentication authentication){
        int customerId = authenticationUtils.getLoggedInUserId(authentication);
        CustomerLoginInfo customerLoginInfo = customerLoginInfoService.findById(customerId);
        Customer customer = customerService.findByEmail(customerLoginInfo.getEmail());
        List<Lead> leads = leadService.getCustomerLeads(customer.getCustomerId());

        model.addAttribute("leads", leads);
        return "customer-info/my-leads";
    }

    @GetMapping("/my-contracts")
    public String showMyContracts(Model model, Authentication authentication){
        int customerId = authenticationUtils.getLoggedInUserId(authentication);
        CustomerLoginInfo customerLoginInfo = customerLoginInfoService.findById(customerId);
        Customer customer = customerService.findByEmail(customerLoginInfo.getEmail());
        List<Contract> contracts = contractService.getContractsVisibleToCustomer(customer.getCustomerId());

        model.addAttribute("contracts", contracts);
        return "customer-info/my-contracts";
    }

    @GetMapping("/ticket/{id}")
    public String showTicketDetails(@PathVariable("id") int id, Model model, Authentication authentication) {
        Ticket ticket = ticketService.findByTicketId(id);
        if (ticket == null || !isLoggedInCustomer(ticket.getCustomer(), authentication)) {
            return "error/access-denied";
        }
        model.addAttribute("ticket",ticket);
        model.addAttribute("survey", surveyService.getSurvey(id));
        model.addAttribute("readyToRate", surveyService.isReadyToRate(ticket));
        model.addAttribute("notResolvedMessage", SurveyService.NOT_RESOLVED_MESSAGE);
        return "customer-info/ticket-detail";
    }

    /** Module 3, UC-14 Submit Satisfaction Survey. */
    @PostMapping("/ticket/{id}/rate")
    public String rateTicket(@PathVariable("id") int id, @RequestParam(value = "rating", required = false) String rating,
                             @RequestParam(value = "comment", required = false) String comment,
                             Authentication authentication, RedirectAttributes redirectAttributes) {
        Customer customer = loggedInCustomer(authentication);
        if (customer == null) {
            return "error/access-denied";
        }
        try {
            surveyService.submit(id, customer.getCustomerId(), rating, comment);
            redirectAttributes.addFlashAttribute("successMessage", "Thank you for your feedback!");
        } catch (AccessDeniedException e) {
            return "error/access-denied";
        } catch (IllegalArgumentException e) {
            keepInput(e.getMessage(), rating, comment, redirectAttributes);
        } catch (RuntimeException e) {
            keepInput("Your rating could not be saved. Please try again.", rating, comment, redirectAttributes);
        }
        return "redirect:/customer/ticket/" + id;
    }

    private void keepInput(String errorMessage, String rating, String comment, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("errorMessage", errorMessage);
        redirectAttributes.addFlashAttribute("rating", rating);
        redirectAttributes.addFlashAttribute("comment", comment);
    }

    /** Customers log in with their email address. */
    private Customer loggedInCustomer(Authentication authentication) {
        return customerService.findByEmail(authentication.getName());
    }

    /** Checks that a ticket, lead or contract of this owner may be shown to the logged-in customer. */
    private boolean isLoggedInCustomer(Customer owner, Authentication authentication) {
        Customer customer = loggedInCustomer(authentication);
        return owner != null && customer != null && Objects.equals(owner.getCustomerId(), customer.getCustomerId());
    }

    @GetMapping("/lead/{id}")
    public String showLeadDetails(@PathVariable("id") int id, Model model, Authentication authentication) {
        Lead lead = leadService.findByLeadId(id);

        if (lead == null) {
            return "error/not-found";
        }
        if (!isLoggedInCustomer(lead.getCustomer(), authentication)) {
            return "error/access-denied";
        }

        List<File> files = lead.getFiles();
        List<Attachment> attachments = new ArrayList<>();
        for (File file : files) {
            String base64Data = Base64.getEncoder().encodeToString(file.getFileData());
            Attachment attachment = new Attachment(file.getFileName(), base64Data, file.getFileType());
            attachments.add(attachment);
        }
        model.addAttribute("lead",lead);
        model.addAttribute("attachments",attachments);
        return "customer-info/lead-detail";
    }
    @GetMapping("/contract/{id}")
    public String showContractDetails(@PathVariable("id") int id, Model model, Authentication authentication) {
        Contract contract = contractService.findByContractId(id);

        if (contract == null) {
            return "error/not-found";
        }
        if (!isLoggedInCustomer(contract.getCustomer(), authentication) || !contractService.isVisibleToCustomer(contract)) {
            return "error/access-denied";
        }

        List<File> files = contract.getFiles();
        List<Attachment> attachments = new ArrayList<>();
        for (File file : files) {
            String base64Data = Base64.getEncoder().encodeToString(file.getFileData());
            Attachment attachment = new Attachment(file.getFileName(), base64Data, file.getFileType());
            attachments.add(attachment);
        }
        model.addAttribute("contract",contract);
        model.addAttribute("attachments",attachments);
        return "customer-info/contract-detail";
    }
}
