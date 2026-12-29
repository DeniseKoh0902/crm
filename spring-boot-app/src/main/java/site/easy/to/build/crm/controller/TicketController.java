package site.easy.to.build.crm.controller;

import jakarta.persistence.EntityManager;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.util.Pair;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import site.easy.to.build.crm.entity.*;
import site.easy.to.build.crm.entity.settings.TicketEmailSettings;
import site.easy.to.build.crm.google.service.acess.GoogleAccessService;
import site.easy.to.build.crm.google.service.gmail.GoogleGmailApiService;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.email.EmailException;
import site.easy.to.build.crm.service.email.EmailService;
import site.easy.to.build.crm.service.settings.TicketEmailSettingsService;
import site.easy.to.build.crm.service.ticket.SlaService;
import site.easy.to.build.crm.service.ticket.SurveyService;
import site.easy.to.build.crm.service.ticket.TicketService;
import site.easy.to.build.crm.service.ticket.TicketStatusService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.*;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.security.GeneralSecurityException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Controller
@RequestMapping("/employee/ticket")
public class TicketController {

    private final TicketService ticketService;
    private final AuthenticationUtils authenticationUtils;
    private final UserService userService;
    private final CustomerService customerService;
    private final TicketEmailSettingsService ticketEmailSettingsService;
    private final GoogleGmailApiService googleGmailApiService;
    private final EntityManager entityManager;
    private final TicketStatusService ticketStatusService;
    private final SlaService slaService;
    private final EmailService emailService;
    private final SurveyService surveyService;
    private final String baseUrl;


    @Autowired
    public TicketController(TicketService ticketService, AuthenticationUtils authenticationUtils, UserService userService, CustomerService customerService,
                            TicketEmailSettingsService ticketEmailSettingsService, GoogleGmailApiService googleGmailApiService, EntityManager entityManager,
                            TicketStatusService ticketStatusService, SlaService slaService, EmailService emailService,
                            SurveyService surveyService, @Value("${app.base-url}") String baseUrl) {
        this.ticketService = ticketService;
        this.authenticationUtils = authenticationUtils;
        this.userService = userService;
        this.customerService = customerService;
        this.ticketEmailSettingsService = ticketEmailSettingsService;
        this.googleGmailApiService = googleGmailApiService;
        this.entityManager = entityManager;
        this.ticketStatusService = ticketStatusService;
        this.slaService = slaService;
        this.emailService = emailService;
        this.surveyService = surveyService;
        this.baseUrl = baseUrl;
    }

    @GetMapping("/show-ticket/{id}")
    public String showTicketDetails(@PathVariable("id") int id, Model model, Authentication authentication) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);
        Ticket ticket = ticketService.findByTicketId(id);
        String errorPage = checkTicketAccess(ticket, loggedInUser, authentication);
        if(errorPage != null) {
            return errorPage;
        }

        model.addAttribute("statusHistory", ticketStatusService.getHistory(id));
        model.addAttribute("deadlineText", slaService.getDeadlineText(ticket));
        model.addAttribute("finished", slaService.isFinished(ticket));
        model.addAttribute("ticket",ticket);
        return "ticket/show-ticket";
    }

    @GetMapping("/change-status/{id}")
    public String showChangeStatusForm(@PathVariable("id") int id, Model model, Authentication authentication) {
        User loggedInUser = userService.findById(authenticationUtils.getLoggedInUserId(authentication));
        Ticket ticket = ticketService.findByTicketId(id);
        String errorPage = checkTicketAccess(ticket, loggedInUser, authentication);
        if(errorPage != null) {
            return errorPage;
        }

        model.addAttribute("ticket", ticket);
        model.addAttribute("allowedStatuses", ticketStatusService.getAllowedNextStatuses(ticket.getStatus()));
        return "ticket/change-status";
    }

    @PostMapping("/change-status/{id}")
    public String changeStatus(@PathVariable("id") int id, @RequestParam(value = "newStatus", required = false) String newStatus,
                               @RequestParam(value = "note", required = false) String note,
                               Authentication authentication, RedirectAttributes redirectAttributes) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);
        Ticket ticket = ticketService.findByTicketId(id);
        String errorPage = checkTicketAccess(ticket, loggedInUser, authentication);
        if(errorPage != null) {
            return errorPage;
        }

        TicketStatusHistory change;
        try {
            change = ticketStatusService.changeStatus(id, newStatus, loggedInUser.getUsername(), note);
        } catch (IllegalArgumentException e) {
            return backToChangeStatus(id, e.getMessage(), note, redirectAttributes);
        } catch (RuntimeException e) {
            return backToChangeStatus(id, "The status could not be changed. Please try again.", note, redirectAttributes);
        }

        // The status is already saved here, so a deadline or email problem must not undo it
        List<String> warnings = new ArrayList<>();
        try {
            slaService.updateDeadlineAfterStatusChange(ticket, change.getNewStatus());
        } catch (RuntimeException e) {
            warnings.add("Status updated, but the SLA deadline could not be set.");
        }
        boolean emailFailed = false;
        try {
            Map<String, Pair<String, String>> changes = Map.of("status", Pair.of(change.getOldStatus(), change.getNewStatus()));
            sendChangeEmails(changes, userId, authentication, ticket.getCustomer());
        } catch (Exception e) {
            emailFailed = true;
        }
        if("resolved".equals(change.getNewStatus())) {
            try {
                sendResolvedEmail(ticket);
            } catch (Exception e) {
                emailFailed = true;
            }
        }
        if(emailFailed) {
            warnings.add("Status updated, but the email to the customer could not be sent.");
        }
        if(warnings.isEmpty()) {
            redirectAttributes.addFlashAttribute("successMessage", "Status updated");
        } else {
            redirectAttributes.addFlashAttribute("warningMessage", String.join(" ", warnings));
        }
        return "redirect:/employee/ticket/show-ticket/" + id;
    }

    @GetMapping("/manager/all-tickets")
    public String showAllTickets(Model model) {
        List<Ticket> tickets = ticketService.findAll();
        model.addAttribute("tickets",tickets);
        model.addAttribute("deadlineTexts", slaService.getDeadlineTexts(tickets));
        return "ticket/my-tickets";
    }

    @GetMapping("/created-tickets")
    public String showCreatedTicket(Model model, Authentication authentication) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        List<Ticket> tickets = ticketService.findManagerTickets(userId);
        model.addAttribute("tickets",tickets);
        model.addAttribute("deadlineTexts", slaService.getDeadlineTexts(tickets));
        return "ticket/my-tickets";
    }

    @GetMapping("/assigned-tickets")
    public String showEmployeeTicket(Model model, Authentication authentication) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        List<Ticket> tickets = ticketService.findEmployeeTickets(userId);
        model.addAttribute("tickets",tickets);
        model.addAttribute("deadlineTexts", slaService.getDeadlineTexts(tickets));
        return "ticket/my-tickets";
    }
    @GetMapping("/create-ticket")
    public String showTicketCreationForm(Model model, Authentication authentication) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User user = userService.findById(userId);
        if(user.isInactiveUser()) {
            return "error/account-inactive";
        }
        List<User> employees = new ArrayList<>();
        List<Customer> customers;

        if(AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
            employees = userService.findAll();
            customers = customerService.findAll();
        } else {
            employees.add(user);
            customers = customerService.findByUserId(user.getId());
        }

        model.addAttribute("employees",employees);
        model.addAttribute("customers",customers);
        model.addAttribute("ticket", new Ticket());
        return "ticket/create-ticket";
    }

    @PostMapping("/create-ticket")
    public String createTicket(@ModelAttribute("ticket") @Validated Ticket ticket, BindingResult bindingResult, @RequestParam("customerId") int customerId,
                               @RequestParam Map<String, String> formParams, Model model,
                               @RequestParam("employeeId") int employeeId, Authentication authentication) {

        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User manager = userService.findById(userId);
        if(manager == null) {
            return "error/500";
        }
        if(manager.isInactiveUser()) {
            return "error/account-inactive";
        }
        if(bindingResult.hasErrors()) {
            List<User> employees = new ArrayList<>();
            List<Customer> customers;

            if(AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
                employees = userService.findAll();
                customers = customerService.findAll();
            } else {
                employees.add(manager);
                customers = customerService.findByUserId(manager.getId());
            }

            model.addAttribute("employees",employees);
            model.addAttribute("customers",customers);
            return "ticket/create-ticket";
        }

        User employee = userService.findById(employeeId);
        Customer customer = customerService.findByCustomerId(customerId);

        if(employee == null || customer == null) {
            return "error/500";
        }
        if(AuthorizationUtil.hasRole(authentication, "ROLE_EMPLOYEE")) {
            if(userId != employeeId || customer.getUser().getId() != userId) {
                return "error/500";
            }
        }

        ticket.setCustomer(customer);
        ticket.setManager(manager);
        ticket.setEmployee(employee);
        ticket.setCreatedAt(LocalDateTime.now());

        Ticket createdTicket = ticketService.save(ticket);
        slaService.setDeadlineForNewTicket(createdTicket);

        return "redirect:/employee/ticket/assigned-tickets";
    }

    @GetMapping("/update-ticket/{id}")
    public String showTicketUpdatingForm(Model model, @PathVariable("id") int id, Authentication authentication) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);
        if(loggedInUser.isInactiveUser()) {
            return "error/account-inactive";
        }

        Ticket ticket = ticketService.findByTicketId(id);
        if(ticket == null) {
            return "error/not-found";
        }

        User employee = ticket.getEmployee();
        if(!AuthorizationUtil.checkIfUserAuthorized(employee,loggedInUser) && !AuthorizationUtil.hasRole(authentication,"ROLE_MANAGER")) {
            return "error/access-denied";
        }

        List<User> employees = new ArrayList<>();
        List<Customer> customers = new ArrayList<>();

        if(AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
            employees = userService.findAll();
            customers = customerService.findAll();
        } else {
            employees.add(loggedInUser);
            //In case Employee's manager assign lead for the employee with a customer that's not created by this employee
            //As a result of that the employee mustn't change the customer
            if(!Objects.equals(employee.getId(), ticket.getManager().getId())) {
                customers.add(ticket.getCustomer());
            } else {
                customers = customerService.findByUserId(loggedInUser.getId());
            }
        }

        model.addAttribute("employees",employees);
        model.addAttribute("customers",customers);
        model.addAttribute("ticket", ticket);
        return "ticket/update-ticket";
    }

    @PostMapping("/update-ticket")
    public String updateTicket(@ModelAttribute("ticket") @Validated Ticket ticket, BindingResult bindingResult,
                               @RequestParam("customerId") int customerId, @RequestParam("employeeId") int employeeId,
                               Authentication authentication, Model model) throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {

        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);

        Ticket previousTicket = ticketService.findByTicketId(ticket.getTicketId());
        String errorPage = checkTicketAccess(previousTicket, loggedInUser, authentication);
        if(errorPage != null) {
            return errorPage;
        }
        Ticket originalTicket = new Ticket();
        BeanUtils.copyProperties(previousTicket, originalTicket);

        // Never taken from the form: the status only changes through change-status
        ticket.setStatus(originalTicket.getStatus());
        ticket.setCreatedAt(originalTicket.getCreatedAt());

        User manager = originalTicket.getManager();
        User employee = userService.findById(employeeId);
        Customer customer = customerService.findByCustomerId(customerId);

        if(manager == null || employee ==null || customer == null) {
            return "error/500";
        }

        if(bindingResult.hasErrors()) {
            ticket.setEmployee(employee);
            ticket.setManager(manager);
            ticket.setCustomer(customer);

            List<User> employees = new ArrayList<>();
            List<Customer> customers = new ArrayList<>();

            if(AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
                employees = userService.findAll();
                customers = customerService.findAll();
            } else {
                employees.add(loggedInUser);
                //In case Employee's manager assign lead for the employee with a customer that's not created by this employee
                //As a result of that the employee mustn't change the customer
                if(!Objects.equals(employee.getId(), ticket.getManager().getId())) {
                    customers.add(ticket.getCustomer());
                } else {
                    customers = customerService.findByUserId(loggedInUser.getId());
                }
            }

            model.addAttribute("employees",employees);
            model.addAttribute("customers",customers);
            return "ticket/update-ticket";
        }
        if(manager.getId() == employeeId) {
            if (!AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER") && customer.getUser().getId() != userId) {
                return "error/500";
            }
        } else {
            if(!AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER") && originalTicket.getCustomer().getCustomerId() != customerId) {
                return "error/500";
            }
        }

        if(AuthorizationUtil.hasRole(authentication, "ROLE_EMPLOYEE") && employee.getId() != userId) {
            return "error/500";
        }

        ticket.setCustomer(customer);
        ticket.setManager(manager);
        ticket.setEmployee(employee);
        Ticket currentTicket = ticketService.save(ticket);
        slaService.updateDeadlineAfterPriorityChange(currentTicket, originalTicket.getPriority());

        List<String> properties = DatabaseUtil.getColumnNames(entityManager, Ticket.class);
        Map<String, Pair<String,String>> changes = LogEntityChanges.trackChanges(originalTicket,currentTicket,properties);
        sendChangeEmails(changes, userId, authentication, customer);

        return "redirect:/employee/ticket/assigned-tickets";
    }

    @PostMapping("/delete-ticket/{id}")
    public String deleteTicket(@PathVariable("id") int id, Authentication authentication){
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);
        if(loggedInUser.isInactiveUser()) {
            return "error/account-inactive";
        }

        Ticket ticket = ticketService.findByTicketId(id);

        User employee = ticket.getEmployee();
        if(!AuthorizationUtil.checkIfUserAuthorized(employee,loggedInUser)) {
            return "error/access-denied";
        }

        ticketService.delete(ticket);
        return "redirect:/employee/ticket/assigned-tickets";
    }

    /** Returns the error page to show, or null if the user may open this ticket. */
    private String checkTicketAccess(Ticket ticket, User loggedInUser, Authentication authentication) {
        if(loggedInUser.isInactiveUser()) {
            return "error/account-inactive";
        }
        if(ticket == null) {
            return "error/not-found";
        }
        if(!AuthorizationUtil.checkIfUserAuthorized(ticket.getEmployee(), loggedInUser) && !AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
            return "error/access-denied";
        }
        return null;
    }

    // Redirects so that the form shows the status from the database, not the one that was rolled back
    private String backToChangeStatus(int id, String errorMessage, String note, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("errorMessage", errorMessage);
        redirectAttributes.addFlashAttribute("note", note);
        return "redirect:/employee/ticket/change-status/" + id;
    }

    /** UC-14: asks the customer to rate the support, unless the ticket is rated or the customer switched status emails off. */
    private void sendResolvedEmail(Ticket ticket) throws EmailException {
        Customer customer = ticket.getCustomer();
        if(surveyService.getSurvey(ticket.getTicketId()) != null || !wantsStatusEmails(customer)) {
            return;
        }
        String subject = "Ticket #" + ticket.getTicketId() + " is resolved: " + ticket.getSubject();
        String text = "Hello " + customer.getName() + ",\n\n"
                + "Your ticket #" + ticket.getTicketId() + " \"" + ticket.getSubject() + "\" is resolved.\n\n"
                + "Please rate our support here:\n"
                + baseUrl + "customer/ticket/" + ticket.getTicketId() + "\n";
        emailService.sendText(customer.getEmail(), subject, text);
    }

    /** No saved settings means yes. The settings page saves a box without a tick as null, so null means no. */
    private boolean wantsStatusEmails(Customer customer) {
        if(customer.getCustomerLoginInfo() == null) {
            return true;
        }
        TicketEmailSettings settings = ticketEmailSettingsService.findByCustomerId(customer.getCustomerLoginInfo().getId());
        return settings == null || Boolean.TRUE.equals(settings.getStatus());
    }

    /** Emails can only be sent when the user logged in with Google and allowed Gmail access. */
    private void sendChangeEmails(Map<String, Pair<String, String>> changes, int userId, Authentication authentication,
                                  Customer customer) throws NoSuchMethodException, IllegalAccessException, InvocationTargetException {
        boolean isGoogleUser = !(authentication instanceof UsernamePasswordAuthenticationToken);

        if(isGoogleUser && googleGmailApiService != null) {
            OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
            if(oAuthUser.getGrantedScopes().contains(GoogleAccessService.SCOPE_GMAIL)) {
                processEmailSettingsChanges(changes, userId, oAuthUser, customer);
            }
        }
    }

    private void processEmailSettingsChanges(Map<String, Pair<String, String>> changes, int userId, OAuthUser oAuthUser,
                                             Customer customer) throws NoSuchMethodException, IllegalAccessException, InvocationTargetException {
        for (Map.Entry<String, Pair<String, String>> entry : changes.entrySet()) {
            String property = entry.getKey();
            String propertyName = StringUtils.replaceCharToCamelCase(property, '_');
            propertyName = StringUtils.replaceCharToCamelCase(propertyName, ' ');

            String prevState = entry.getValue().getFirst();
            String nextState = entry.getValue().getSecond();

            TicketEmailSettings ticketEmailSettings = ticketEmailSettingsService.findByUserId(userId);

            CustomerLoginInfo customerLoginInfo = customer.getCustomerLoginInfo();
            TicketEmailSettings customerTicketEmailSettings = ticketEmailSettingsService.findByCustomerId(customerLoginInfo.getId());

            if (ticketEmailSettings != null) {
                String getterMethodName = "get" + StringUtils.capitalizeFirstLetter(propertyName);
                Method getterMethod = TicketEmailSettings.class.getMethod(getterMethodName);
                Boolean propertyValue = (Boolean) getterMethod.invoke(ticketEmailSettings);

                Boolean isCustomerLikeToGetNotified = true;
                if(customerTicketEmailSettings != null) {
                    isCustomerLikeToGetNotified = (Boolean) getterMethod.invoke(customerTicketEmailSettings);
                }

                if (isCustomerLikeToGetNotified != null && propertyValue != null && propertyValue && isCustomerLikeToGetNotified) {
                    String emailTemplateGetterMethodName = "get" + StringUtils.capitalizeFirstLetter(propertyName) + "EmailTemplate";
                    Method emailTemplateGetterMethod = TicketEmailSettings.class.getMethod(emailTemplateGetterMethodName);
                    EmailTemplate emailTemplate = (EmailTemplate) emailTemplateGetterMethod.invoke(ticketEmailSettings);
                    String body = emailTemplate.getContent();

                    property = property.replace(' ', '_');
                    String regex = "\\{\\{(.*?)\\}\\}";
                    Pattern pattern = Pattern.compile(regex);
                    Matcher matcher = pattern.matcher(body);

                    while (matcher.find()) {
                        String placeholder = matcher.group(1);
                        if (placeholder.contains("previous") && placeholder.contains(property)) {
                            body = body.replace("{{" + placeholder + "}}", prevState);
                        } else if (placeholder.contains("next") && placeholder.contains(property)) {
                            body = body.replace("{{" + placeholder + "}}", nextState);
                        }
                    }

                    try {
                        googleGmailApiService.sendEmail(oAuthUser, customer.getEmail(), emailTemplate.getName(), body);
                    } catch (IOException | GeneralSecurityException e) {
                        throw new RuntimeException(e);
                    }
                }
            }
        }
    }
}
