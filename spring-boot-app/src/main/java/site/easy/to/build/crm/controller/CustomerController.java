package site.easy.to.build.crm.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.CustomerLoginInfo;
import site.easy.to.build.crm.entity.OAuthUser;
import site.easy.to.build.crm.entity.Segment;
import site.easy.to.build.crm.entity.SegmentCriteria;
import site.easy.to.build.crm.entity.User;
import site.easy.to.build.crm.google.service.acess.GoogleAccessService;
import site.easy.to.build.crm.google.service.gmail.GoogleGmailApiService;
import site.easy.to.build.crm.service.audit.AuditLogService;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.customer.CustomerCsvService;
import site.easy.to.build.crm.service.customer.CustomerLoginInfoService;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.customer.DuplicateCustomerService;
import site.easy.to.build.crm.service.customer.ImportResult;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.segment.CustomerSegmentService;
import site.easy.to.build.crm.service.ticket.TicketService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.AuthenticationUtils;
import site.easy.to.build.crm.util.AuthorizationUtil;
import site.easy.to.build.crm.util.EmailTokenUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/employee/customer")
public class CustomerController {

    private static final Logger log = LoggerFactory.getLogger(CustomerController.class);
    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final CustomerService customerService;
    private final UserService userService;
    private final CustomerLoginInfoService customerLoginInfoService;
    private final AuthenticationUtils authenticationUtils;
    private final GoogleGmailApiService googleGmailApiService;
    private final Environment environment;
    private final TicketService ticketService;
    private final ContractService contractService;
    private final LeadService leadService;
    private final AuditLogService auditLogService;
    private final CustomerSegmentService customerSegmentService;
    private final DuplicateCustomerService duplicateCustomerService;
    private final CustomerCsvService customerCsvService;

    @Autowired
    public CustomerController(CustomerService customerService, UserService userService, CustomerLoginInfoService customerLoginInfoService,
                              AuthenticationUtils authenticationUtils, GoogleGmailApiService googleGmailApiService, Environment environment,
                              TicketService ticketService, ContractService contractService, LeadService leadService,
                              AuditLogService auditLogService, CustomerSegmentService customerSegmentService,
                              DuplicateCustomerService duplicateCustomerService, CustomerCsvService customerCsvService) {
        this.customerService = customerService;
        this.userService = userService;
        this.customerLoginInfoService = customerLoginInfoService;
        this.authenticationUtils = authenticationUtils;
        this.googleGmailApiService = googleGmailApiService;
        this.environment = environment;
        this.ticketService = ticketService;
        this.contractService = contractService;
        this.leadService = leadService;
        this.auditLogService = auditLogService;
        this.customerSegmentService = customerSegmentService;
        this.duplicateCustomerService = duplicateCustomerService;
        this.customerCsvService = customerCsvService;
    }

    @GetMapping("/manager/all-customers")
    public String getAllCustomers(Model model){
        List<Customer> customers;
        try {
            customers = customerService.findAll();
        } catch (Exception e){
            return "error/500";
        }
        model.addAttribute("customers",customers);
        return "customer/all-customers";
    }

    @GetMapping("/my-customers")
    public String getEmployeeCustomer(Model model, Authentication authentication){
        List<Customer> customers;

        int userId = authenticationUtils.getLoggedInUserId(authentication);
        if(userId == -1) {
            return "error/not-found";
        }
        customers = customerService.findByUserId(userId);
        model.addAttribute("customers",customers);
        return "customer/all-customers";
    }

    @GetMapping("/{id}")
    public String showCustomerDetail(@PathVariable("id") int id, Model model, Authentication authentication) {
        Customer customer = customerService.findByCustomerId(id);
        if(customer == null) {
            return "error/not-found";
        }

        User employee = customer.getUser();
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);
        if(loggedInUser.isInactiveUser()) {
            return "error/account-inactive";
        }
        if(!AuthorizationUtil.hasRole(authentication,"ROLE_MANAGER") && !AuthorizationUtil.checkIfUserAuthorized(employee,loggedInUser)) {
            return "redirect:/access-denied";
        }

        model.addAttribute("customer",customer);
        return "customer/customer-details";
    }

    @GetMapping("/create-customer")
    public String showCreateCustomerForm(Model model, Authentication authentication){
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User user = userService.findById(userId);
        if(user.isInactiveUser()) {
            return "error/account-inactive";
        }
        boolean hasGoogleGmailAccess = false;
        boolean isGoogleUser = false;
        if(!(authentication instanceof UsernamePasswordAuthenticationToken)) {
            isGoogleUser = true;
            OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
            if(oAuthUser.getGrantedScopes().contains(GoogleAccessService.SCOPE_GMAIL)){
                hasGoogleGmailAccess = true;
            }
        }
        model.addAttribute("customer", new Customer());
        model.addAttribute("isGoogleUser", isGoogleUser);
        model.addAttribute("hasGoogleGmailAccess", hasGoogleGmailAccess);

        return "customer/create-customer";
    }

    @PostMapping("/create-customer")
    public String createNewCustomer(@ModelAttribute("customer") @Validated Customer customer, BindingResult bindingResult,
                                    Authentication authentication, @RequestParam(value = "SendEmail", defaultValue = "false") boolean sendEmail, Model model) {

        if(bindingResult.hasErrors()) {
            boolean hasGoogleGmailAccess = false;
            boolean isGoogleUser = false;
            if(!(authentication instanceof UsernamePasswordAuthenticationToken)) {
                isGoogleUser = true;
                OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
                if(oAuthUser.getGrantedScopes().contains(GoogleAccessService.SCOPE_GMAIL)){
                    hasGoogleGmailAccess = true;
                }
            }
            model.addAttribute("isGoogleUser", isGoogleUser);
            model.addAttribute("hasGoogleGmailAccess", hasGoogleGmailAccess);
            return "customer/create-customer";
        }

        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User user = userService.findById(userId);
        if(user.isInactiveUser()) {
            return "error/account-inactive";
        }
        customer.setUser(user);
        customer.setCreatedAt(LocalDateTime.now());

        CustomerLoginInfo customerLoginInfo = new CustomerLoginInfo();
        customerLoginInfo.setEmail(customer.getEmail());
        String token = EmailTokenUtils.generateToken();
        customerLoginInfo.setToken(token);
        customerLoginInfo.setPasswordSet(false);

        CustomerLoginInfo customerLoginInfo1 = customerLoginInfoService.save(customerLoginInfo);
        customer.setCustomerLoginInfo(customerLoginInfo1);
        Customer createdCustomer = customerService.save(customer);
        customerLoginInfo1.setCustomer(createdCustomer);
        auditLogService.record(authentication, "CREATE_CUSTOMER", "Customer #" + createdCustomer.getCustomerId(),
                createdCustomer.getName() + ", " + createdCustomer.getEmail());

        if (!(authentication instanceof UsernamePasswordAuthenticationToken) && sendEmail && googleGmailApiService != null) {
            OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
            String baseUrl = environment.getProperty("app.base-url");
            String url = baseUrl + "set-password?token=" + customerLoginInfo.getToken();
            EmailTokenUtils.sendRegistrationEmail(customerLoginInfo1.getEmail(), customer.getName(), url, oAuthUser, googleGmailApiService);
        }
        return "redirect:/employee/customer/my-customers";
    }

    @PostMapping("/delete-customer/{id}")
    @Transactional
    public String deleteCustomer(@ModelAttribute("customer") Customer tempCustomer, BindingResult bindingResult ,@PathVariable("id") int id,
                                 Authentication authentication, RedirectAttributes redirectAttributes) {
        Customer customer;
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User user = userService.findById(userId);
        if(user.isInactiveUser()) {
            return "error/account-inactive";
        }
        try {
            if(!AuthorizationUtil.hasRole(authentication,"ROLE_MANAGER")) {
                bindingResult.rejectValue("failedErrorMessage", "error.failedErrorMessage",
                        "Sorry, you are not authorized to delete this customer. Only administrators have permission to delete customers.");
                redirectAttributes.addFlashAttribute("bindingResult", bindingResult);
                return "redirect:/employee/customer/my-customers";
            }

            customer = customerService.findByCustomerId(id);
            CustomerLoginInfo customerLoginInfo = customer.getCustomerLoginInfo();

            contractService.deleteAllByCustomer(customer);
            leadService.deleteAllByCustomer(customer);
            ticketService.deleteAllByCustomer(customer);

            customerLoginInfoService.delete(customerLoginInfo);
            customerService.delete(customer);
            auditLogService.record(authentication, "DELETE_CUSTOMER", "Customer #" + id,
                    customer.getName() + ", " + customer.getEmail());

        } catch (Exception e){
            return "error/500";
        }
        return "redirect:/employee/customer/my-customers";
    }

    // ---- UC-1 Segment Customers. The /manager/ part of each URL lets only managers in (SecurityConfig). ----

    @GetMapping("/manager/segments")
    public String showSegments(Model model, Authentication authentication) {
        if(isInactive(authentication)) {
            return "error/account-inactive";
        }
        model.addAttribute("segments", customerSegmentService.findAll());
        model.addAttribute("counts", customerSegmentService.countCustomers());
        return "segment/segments";
    }

    @GetMapping("/manager/segments/create")
    public String showCreateSegmentForm(Model model, Authentication authentication) {
        if(isInactive(authentication)) {
            return "error/account-inactive";
        }
        return segmentForm(model, null, "", new SegmentCriteria());
    }

    @GetMapping("/manager/segments/{id}/edit")
    public String showEditSegmentForm(@PathVariable("id") int id, Model model, Authentication authentication) {
        if(isInactive(authentication)) {
            return "error/account-inactive";
        }
        Segment segment = customerSegmentService.findById(id);
        if(segment == null) {
            return "error/not-found";
        }
        return segmentForm(model, id, segment.getName(), segment.getCriteria());
    }

    @PostMapping("/manager/segments/preview")
    public String previewSegment(@RequestParam(required = false) Integer id, @RequestParam(defaultValue = "") String name,
                                 @RequestParam(required = false) String country, @RequestParam(required = false) String state,
                                 @RequestParam(required = false) String city, @RequestParam(required = false) String position,
                                 Model model, Authentication authentication) {
        if(isInactive(authentication)) {
            return "error/account-inactive";
        }
        SegmentCriteria criteria = new SegmentCriteria(country, state, city, position);
        if(criteria.isEmpty()) {
            model.addAttribute("errorMessage", "Fill in at least one rule to preview.");
        } else {
            model.addAttribute("customers", customerSegmentService.findCustomers(criteria));
        }
        return segmentForm(model, id, name, criteria);
    }

    @PostMapping("/manager/segments/save")
    public String saveSegment(@RequestParam(required = false) Integer id, @RequestParam(defaultValue = "") String name,
                              @RequestParam(required = false) String country, @RequestParam(required = false) String state,
                              @RequestParam(required = false) String city, @RequestParam(required = false) String position,
                              Model model, Authentication authentication, RedirectAttributes redirectAttributes) {
        if(isInactive(authentication)) {
            return "error/account-inactive";
        }
        SegmentCriteria criteria = new SegmentCriteria(country, state, city, position);
        try {
            if(id == null) {
                customerSegmentService.create(name, criteria);
            } else {
                customerSegmentService.update(id, name, criteria);
            }
        } catch (IllegalArgumentException e) {
            model.addAttribute("errorMessage", e.getMessage());
            return segmentForm(model, id, name, criteria);
        }
        redirectAttributes.addFlashAttribute("successMessage", "Segment saved successfully");
        return "redirect:/employee/customer/manager/segments";
    }

    @PostMapping("/manager/segments/{id}/delete")
    public String deleteSegment(@PathVariable("id") int id, Authentication authentication, RedirectAttributes redirectAttributes) {
        if(isInactive(authentication)) {
            return "error/account-inactive";
        }
        try {
            customerSegmentService.delete(id);
            redirectAttributes.addFlashAttribute("successMessage", "Segment deleted");
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/employee/customer/manager/segments";
    }

    // ---- UC-2 Detect Duplicate Customers and UC-3 Merge Duplicate Customers ----

    @GetMapping("/manager/duplicates")
    public String showDuplicates(Model model, Authentication authentication) {
        if(isInactive(authentication)) {
            return "error/account-inactive";
        }
        try {
            model.addAttribute("groups", duplicateCustomerService.findDuplicates());
        } catch (IllegalStateException e) {
            model.addAttribute("infoMessage", e.getMessage());
        }
        return "customer/duplicates";
    }

    /** Shows two customers side by side. After "Keep this record", {@code keep} is the ID of the chosen one. */
    @GetMapping("/manager/merge")
    public String showMergeForm(@RequestParam(name = "ids", required = false) List<Integer> ids,
                                @RequestParam(required = false) Integer keep, Model model, Authentication authentication,
                                RedirectAttributes redirectAttributes) {
        if(isInactive(authentication)) {
            return "error/account-inactive";
        }
        if(ids == null || new HashSet<>(ids).size() != 2 || ids.size() != 2 || (keep != null && !ids.contains(keep))) {
            redirectAttributes.addFlashAttribute("errorMessage", "Select exactly two customers to merge.");
            return "redirect:/employee/customer/manager/duplicates";
        }
        try {
            model.addAttribute("comparison", duplicateCustomerService.compare(ids.get(0), ids.get(1)));
        } catch (DuplicateCustomerService.CustomerNotFoundException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/employee/customer/manager/duplicates";
        }
        model.addAttribute("keep", keep);
        model.addAttribute("remove", keep == null ? null : ids.get(0).equals(keep) ? ids.get(1) : ids.get(0));
        return "customer/merge";
    }

    @PostMapping("/manager/merge")
    public String mergeCustomers(@RequestParam int keepId, @RequestParam int removeId,
                                 @RequestParam Map<String, String> params,
                                 Authentication authentication, RedirectAttributes redirectAttributes) {
        if(isInactive(authentication)) {
            return "error/account-inactive";
        }
        // Each choice button is sent as from-<field>=<ID of the customer whose value is chosen>.
        Set<String> fieldsFromRemoved = params.entrySet().stream()
                .filter(p -> p.getKey().startsWith("from-") && p.getValue().equals(String.valueOf(removeId)))
                .map(p -> p.getKey().substring("from-".length()))
                .collect(Collectors.toSet());
        try {
            duplicateCustomerService.merge(keepId, removeId, fieldsFromRemoved);
        } catch (DuplicateCustomerService.CustomerNotFoundException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/employee/customer/manager/duplicates";
        } catch (RuntimeException e) {
            log.error("Merging customer {} into {} failed", removeId, keepId, e);
            redirectAttributes.addFlashAttribute("errorMessage", "Merge failed. No changes were made.");
            return "redirect:/employee/customer/manager/duplicates";
        }
        redirectAttributes.addFlashAttribute("successMessage", "Customers merged successfully");
        return hasDuplicates(keepId) ? "redirect:/employee/customer/manager/duplicates" : "redirect:/employee/customer/" + keepId;
    }

    // ---- UC-4 Import and Export Customers by CSV ----

    @GetMapping("/manager/import")
    public String showImportForm(Authentication authentication) {
        return isInactive(authentication) ? "error/account-inactive" : "customer/import";
    }

    @PostMapping("/manager/import")
    public String importCustomers(@RequestParam("file") MultipartFile file, Model model, Authentication authentication) {
        if(isInactive(authentication)) {
            return "error/account-inactive";
        }
        try {
            ImportResult result = customerCsvService.importCsv(file);
            model.addAttribute("result", result);
        } catch (IllegalArgumentException e) {
            model.addAttribute("errorMessage", e.getMessage());
        } catch (RuntimeException e) {
            log.error("Customer import failed", e);
            model.addAttribute("errorMessage", "Import failed. No customers were imported.");
        }
        return "customer/import";
    }

    @GetMapping("/manager/import/sample")
    public ResponseEntity<byte[]> downloadSampleCsv() {
        String sample = CustomerCsvService.IMPORT_HEADER + "\r\n"
                + "Ali bin Abu,ali@example.com,012-345 6789,\"12, Jalan Ampang\",Kuala Lumpur,Wilayah Persekutuan,Malaysia,Manager\r\n"
                + "Mei Ling,meiling@example.com,,,George Town,Penang,Malaysia,\r\n";
        return csvFile("customers-sample.csv", sample.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/manager/export")
    public ResponseEntity<byte[]> exportCustomers(Authentication authentication) {
        if(isInactive(authentication)) {
            return ResponseEntity.status(302).header(HttpHeaders.LOCATION, "/account-inactive").build();
        }
        return csvFile("customers-" + LocalDate.now() + ".csv", customerCsvService.exportCsv());
    }

    private static ResponseEntity<byte[]> csvFile(String fileName, byte[] content) {
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(content);
    }

    private static String segmentForm(Model model, Integer id, String name, SegmentCriteria criteria) {
        model.addAttribute("segmentId", id);
        model.addAttribute("name", name);
        model.addAttribute("criteria", criteria);
        return "segment/segment-form";
    }

    /** True if the customer still has duplicates, e.g. after merging two customers of a group of three. */
    private boolean hasDuplicates(int customerId) {
        try {
            return duplicateCustomerService.findDuplicates().stream().anyMatch(group -> group.contains(customerId));
        } catch (IllegalStateException e) {
            return false;
        }
    }

    private boolean isInactive(Authentication authentication) {
        return userService.findById(authenticationUtils.getLoggedInUserId(authentication)).isInactiveUser();
    }
}
