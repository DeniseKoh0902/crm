package site.easy.to.build.crm.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Nullable;
import jakarta.persistence.EntityManager;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.util.Pair;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import site.easy.to.build.crm.cron.ContractExpirationChecker;
import site.easy.to.build.crm.entity.*;
import site.easy.to.build.crm.entity.settings.ContractEmailSettings;
import site.easy.to.build.crm.google.model.drive.GoogleDriveFolder;
import site.easy.to.build.crm.google.model.gmail.Attachment;
import site.easy.to.build.crm.google.service.acess.GoogleAccessService;
import site.easy.to.build.crm.google.service.drive.GoogleDriveApiService;
import site.easy.to.build.crm.google.service.gmail.GoogleGmailApiService;
import site.easy.to.build.crm.service.audit.AuditLogService;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.drive.GoogleDriveFileService;
import site.easy.to.build.crm.service.email.EmailException;
import site.easy.to.build.crm.service.email.EmailService;
import site.easy.to.build.crm.service.file.FileService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.settings.ContractEmailSettingsService;
import site.easy.to.build.crm.service.user.UserService;
import site.easy.to.build.crm.util.*;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.security.GeneralSecurityException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Controller
@RequestMapping("/employee/contract")
public class ContractController {

    private final ContractService contractService;

    private final AuthenticationUtils authenticationUtils;

    private final UserService userService;

    private final CustomerService customerService;

    private final LeadService leadService;

    private final GoogleDriveApiService googleDriveApiService;
    private final FileUtil fileUtil;
    private final FileService fileService;
    private final GoogleDriveFileService googleDriveFileService;
    private final ContractExpirationChecker contractExpirationChecker;
    private final EntityManager entityManager;
    private final ContractEmailSettingsService contractEmailSettingsService;
    private final GoogleGmailApiService googleGmailApiService;
    private final EmailService emailService;
    private final AuditLogService auditLogService;

    @Autowired
    public ContractController(ContractService contractService, AuthenticationUtils authenticationUtils, UserService userService,
                              CustomerService customerService, LeadService leadService, GoogleDriveApiService googleDriveApiService,
                              FileUtil fileUtil, FileService fileService, GoogleDriveFileService googleDriveFileService,
                              ContractExpirationChecker contractExpirationChecker, EntityManager entityManager,
                              ContractEmailSettingsService contractEmailSettingsService,
                              GoogleGmailApiService googleGmailApiService, EmailService emailService,
                              AuditLogService auditLogService) {
        this.contractService = contractService;
        this.authenticationUtils = authenticationUtils;
        this.userService = userService;
        this.customerService = customerService;
        this.leadService = leadService;
        this.googleDriveApiService = googleDriveApiService;
        this.fileUtil = fileUtil;
        this.fileService = fileService;
        this.googleDriveFileService = googleDriveFileService;
        this.contractExpirationChecker = contractExpirationChecker;
        this.entityManager = entityManager;
        this.contractEmailSettingsService = contractEmailSettingsService;
        this.googleGmailApiService = googleGmailApiService;
        this.emailService = emailService;
        this.auditLogService = auditLogService;
    }

    /** Never taken from the form: the status only changes through the approval actions below. */
    @InitBinder("contract")
    void protectFields(WebDataBinder binder) {
        binder.setDisallowedFields("status", "createdAt", "user", "user.*", "lead", "lead.*", "customer", "customer.*");
    }

    @GetMapping("/show-details/{id}")
    public String showContractDetails(@PathVariable("id") int id, Model model, Authentication authentication) {
        Contract contract = contractService.findByContractId(id);
        if (contract == null) {
            return "error/not-found";
        }
        User employee = contract.getUser();
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);
        if(loggedInUser.isInactiveUser()) {
            return "error/account-inactive";
        }
        if (!AuthorizationUtil.checkIfUserAuthorized(employee, loggedInUser) && !AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
            return "error/access-denied";
        }

        contractExpirationChecker.scheduleContractExpirationCheck(contract);
        List<File> files = contract.getFiles();
        List<Attachment> attachments = new ArrayList<>();
        for (File file : files) {
            String base64Data = Base64.getEncoder().encodeToString(file.getFileData());
            Attachment attachment = new Attachment(file.getFileName(), base64Data, file.getFileType());
            attachments.add(attachment);
        }
        model.addAttribute("contract", contract);
        model.addAttribute("attachments", attachments);
        model.addAttribute("editable", contractService.isEditable(contract.getStatus()));
        model.addAttribute("closeOptions", contractService.getCloseOptions(contract.getStatus()));
        model.addAttribute("approvalHistory", contractService.getApprovalHistory(id));
        return "contract/show-details";
    }

    @PostMapping("/submit/{id}")
    public String submitForApproval(@PathVariable("id") int id, Authentication authentication, RedirectAttributes redirectAttributes) {
        return changeStatus(id, authentication, redirectAttributes, "SUBMIT_CONTRACT", "Contract sent for approval",
                userId -> contractService.submitForApproval(id, userId));
    }

    @PostMapping("/close/{id}")
    public String closeContract(@PathVariable("id") int id, @RequestParam("newStatus") String newStatus,
                                Authentication authentication, RedirectAttributes redirectAttributes) {
        return changeStatus(id, authentication, redirectAttributes, "CLOSE_CONTRACT", "Contract closed",
                userId -> contractService.closeContract(id, newStatus, userId));
    }

    @GetMapping("/manager/pending-approval")
    public String showPendingApproval(Model model) {
        model.addAttribute("contracts", contractService.findPendingApproval());
        model.addAttribute("listTitle", "Contracts waiting for approval");
        return "contract/contracts";
    }

    // Managers only: SecurityConfig protects every URL that contains /manager/
    @PostMapping("/manager/approve/{id}")
    public String approveContract(@PathVariable("id") int id, Authentication authentication, RedirectAttributes redirectAttributes) {
        return changeStatus(id, authentication, redirectAttributes, "APPROVE_CONTRACT", "Contract approved", userId -> {
            contractService.approveContract(id, userId);
            sendDecisionEmail(id, "approved", null, redirectAttributes);
        });
    }

    @PostMapping("/manager/reject/{id}")
    public String rejectContract(@PathVariable("id") int id, @RequestParam(value = "reason", required = false) String reason,
                                 Authentication authentication, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("reason", reason);
        return changeStatus(id, authentication, redirectAttributes, "REJECT_CONTRACT", "Contract rejected", userId -> {
            contractService.rejectContract(id, userId, reason);
            sendDecisionEmail(id, "rejected", reason, redirectAttributes);
        });
    }

    /** Checks who is asking, makes the change, records it in the audit log and returns to the contract page. */
    private String changeStatus(int id, Authentication authentication, RedirectAttributes redirectAttributes,
                                String auditAction, String successMessage, IntConsumer change) {
        Contract contract = contractService.findByContractId(id);
        if (contract == null) {
            return "error/not-found";
        }
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);
        if (loggedInUser.isInactiveUser()) {
            return "error/account-inactive";
        }
        if (!AuthorizationUtil.checkIfUserAuthorized(contract.getUser(), loggedInUser) && !AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
            return "error/access-denied";
        }
        try {
            change.accept(userId);
            auditLogService.record(authentication, auditAction, "Contract #" + id, contract.getSubject());
            redirectAttributes.addFlashAttribute("successMessage", successMessage);
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/employee/contract/show-details/" + id;
    }

    /** The decision is already saved, so an email problem only shows a warning. */
    private void sendDecisionEmail(int id, String decision, String reason, RedirectAttributes redirectAttributes) {
        Contract contract = contractService.findByContractId(id);
        String text = "Your contract \"" + contract.getSubject() + "\" (#" + id + ") was " + decision + "."
                + (reason == null ? "" : "\n\nReason: " + reason.trim() + "\n\nYou can edit the contract and submit it again.");
        try {
            emailService.sendText(contract.getUser().getEmail(), "Contract " + decision + ": " + contract.getSubject(), text);
        } catch (EmailException e) {
            redirectAttributes.addFlashAttribute("warningMessage", "The decision is saved, but the email to the employee could not be sent.");
        }
    }

    @GetMapping("/manager/show-all")
    public String getAllContracts(Model model) {
        List<Contract> contracts = contractService.findAll();
        model.addAttribute("contracts", contracts);
        return "contract/contracts";
    }

    @GetMapping("/my-contracts")
    public String getEmployeeContracts(Model model, Authentication authentication) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        List<Contract> contracts = contractService.getEmployeeCreatedContracts(userId);
        model.addAttribute("contracts", contracts);
        return "contract/contracts";
    }

    @GetMapping("/customer-contracts/{customerId}")
    public String getCustomerContracts(Model model, @PathVariable("customerId") int customerId, Authentication authentication) {
        List<Contract> contracts = contractService.getCustomerContracts(customerId);
        //TODO after activate the login by customer do the authorization check
        model.addAttribute("contracts", contracts);
        return "contract/contracts";
    }

    @GetMapping("/create")
    public String showCreatingForm(Model model, @RequestParam(value = "leadId", required = false) Integer leadId, Authentication authentication) {

        Lead lead = (leadId != null) ? leadService.findByLeadId(leadId) : null;
        List<Attachment> attachments = new ArrayList<>();

        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User user = userService.findById(userId);
        if (user.isInactiveUser()) {
            return "error/account-inactive";
        }

        List<Customer> customers;

        if (AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
            customers = customerService.findAll();
        } else {
            customers = customerService.findByUserId(userId);
        }

        List<GoogleDriveFolder> folders = null;
        boolean hasGoogleDriveAccess = false;
        if (!(authentication instanceof UsernamePasswordAuthenticationToken) && googleDriveApiService != null) {
            OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
            try {
                hasGoogleDriveAccess = authenticationUtils.checkIfAppHasAccess(GoogleAccessService.SCOPE_DRIVE, oAuthUser);
                if (hasGoogleDriveAccess) {
                    folders = googleDriveApiService.listFolders(oAuthUser);
                }
            } catch (IOException | GeneralSecurityException e) {
                throw new RuntimeException(e);
            }
        }

        model.addAttribute("customers", customers);
        model.addAttribute("lead", lead);
        model.addAttribute("folders", folders);
        model.addAttribute("attachments", attachments);
        model.addAttribute("hasGoogleDriveAccess", hasGoogleDriveAccess);
        model.addAttribute("contract", new Contract());

        return "contract/create";
    }

    @PostMapping("/create")
    public String createNewContract(@ModelAttribute("contract") @Validated Contract contract, BindingResult bindingResult, @RequestParam("customerId") int customerId,
                                    @RequestParam("leadId") @Nullable Integer leadId, Authentication authentication, Model model,
                                    @RequestParam("allFiles") @Nullable String files, @RequestParam("folderId") @Nullable String folderId)
            throws IOException, GeneralSecurityException {

        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User employee = userService.findById(userId);
        if (employee.isInactiveUser()) {
            return "error/account-inactive";
        }
        Customer customer = customerService.findByCustomerId(customerId);

        if (customer == null || customer.getUser().getId() != userId && !AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
            return "error/500";
        }

        Lead lead = (leadId != null) ? leadService.findByLeadId(leadId) : null;
        if (lead != null) {
            contract.setLead(lead);
        }

        if (bindingResult.hasErrors()) {
            List<Customer> customers;
            List<Attachment> attachments = new ArrayList<>();
            if (AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
                customers = customerService.findAll();
            } else {
                customers = customerService.findByUserId(userId);
            }

            List<GoogleDriveFolder> folders = null;
            boolean hasGoogleDriveAccess = false;
            if (!(authentication instanceof UsernamePasswordAuthenticationToken) && googleDriveApiService != null) {
                OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
                try {
                    hasGoogleDriveAccess = authenticationUtils.checkIfAppHasAccess(GoogleAccessService.SCOPE_DRIVE, oAuthUser);
                    if (hasGoogleDriveAccess) {
                        folders = googleDriveApiService.listFolders(oAuthUser);
                    }
                } catch (IOException | GeneralSecurityException e) {
                    throw new RuntimeException(e);
                }
            }

            model.addAttribute("customers", customers);
            model.addAttribute("lead", lead);
            model.addAttribute("folders", folders);
            model.addAttribute("attachments", attachments);
            model.addAttribute("hasGoogleDriveAccess", hasGoogleDriveAccess);
            return "contract/create";
        }
        contract.setContractId(0);     // always a new contract, whatever the form sent
        contract.setCustomer(customer);
        contract.setUser(employee);
        contract.setGoogleDriveFolderId(folderId);
        contract.setCreatedAt(LocalDateTime.now());

        ObjectMapper objectMapper = new ObjectMapper();
        List<Attachment> allFiles = objectMapper.readValue(files, new TypeReference<List<Attachment>>() {
        });

        if (!(authentication instanceof UsernamePasswordAuthenticationToken) && googleDriveApiService != null) {
            OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
            try {
                if (folderId != null && !folderId.isEmpty()) {
                    googleDriveApiService.checkFolderExists(oAuthUser, folderId);
                }
            } catch (IOException | GeneralSecurityException e) {
                return "error/500";
            }
        }

        Contract createdContract = contractService.save(contract);
        fileUtil.saveFiles(allFiles, createdContract);

        if (contract.getGoogleDrive() != null) {
            fileUtil.saveGoogleDriveFiles(authentication, allFiles, folderId, createdContract);
        }

        return "redirect:/employee/contract/my-contracts";
    }

    @GetMapping("/update/{id}")
    public String showUpdateForm(Model model, Authentication authentication, @PathVariable("id") int id, RedirectAttributes redirectAttributes) {
        Contract contract = contractService.findByContractId(id);
        if (contract == null) {
            return "error/not-found";
        }
        User employee = contract.getUser();
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);
        if (loggedInUser.isInactiveUser()) {
            return "error/account-inactive";
        }

        if (!AuthorizationUtil.checkIfUserAuthorized(employee, loggedInUser) && !AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
            return "error/access-denied";
        }
        if (!contractService.isEditable(contract.getStatus())) {
            return cannotEdit(id, redirectAttributes);
        }

        List<Customer> customers;
        if (AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
            customers = customerService.findAll();
        } else {
            customers = customerService.findByUserId(userId);
        }

        List<File> files = contract.getFiles();

        List<Attachment> attachments = new ArrayList<>();
        for (File file : files) {
            String base64Data = Base64.getEncoder().encodeToString(file.getFileData());
            Attachment attachment = new Attachment(file.getFileName(), base64Data, file.getFileType());
            attachments.add(attachment);
        }

        List<GoogleDriveFolder> folders = null;

        boolean hasGoogleDriveAccess = false;
        if (!(authentication instanceof UsernamePasswordAuthenticationToken) && googleDriveApiService != null) {
            OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
            List<GoogleDriveFile> googleDriveFiles = contract.getGoogleDriveFiles();
            try {
                hasGoogleDriveAccess = authenticationUtils.checkIfAppHasAccess(GoogleAccessService.SCOPE_DRIVE, oAuthUser);
                if (hasGoogleDriveAccess) {
                    folders = googleDriveApiService.listFolders(oAuthUser);
                }

                fileUtil.updateFilesBasedOnGoogleDriveFiles(oAuthUser, googleDriveFiles, contract);

            } catch (IOException | GeneralSecurityException e) {
                throw new RuntimeException(e);
            }
        }

        model.addAttribute("customers", customers);
        model.addAttribute("folders", folders);
        model.addAttribute("attachments", attachments);
        model.addAttribute("hasGoogleDriveAccess", hasGoogleDriveAccess);
        model.addAttribute("contract", contract);

        return "contract/update";
    }

    @PostMapping("/update")
    public String updateContract(@ModelAttribute("contract") @Validated Contract contract, BindingResult bindingResult,
                                 Authentication authentication, @RequestParam("customerId") int customerId, Model model,
                                 @RequestParam("allFiles") @Nullable String files, @RequestParam("folderId") @Nullable String folderId,
                                 RedirectAttributes redirectAttributes) throws JsonProcessingException {

        Contract prevContract = contractService.findByContractId(contract.getContractId());
        if (prevContract == null) {
            return "error/500";
        }
        Contract originalContract = new Contract();
        BeanUtils.copyProperties(prevContract, originalContract);

        int userId = authenticationUtils.getLoggedInUserId(authentication);

        Customer customer = customerService.findByCustomerId(customerId);
        User employee = userService.findById(userId);
        if (employee.isInactiveUser()) {
            return "error/account-inactive";
        }
        if (customer == null || (customer.getUser().getId() != userId && !AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER"))) {
            return "error/500";
        }
        if (!AuthorizationUtil.checkIfUserAuthorized(prevContract.getUser(), employee) && !AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
            return "error/access-denied";
        }
        // Checked before the files are touched
        if (!contractService.isEditable(prevContract.getStatus())) {
            return cannotEdit(contract.getContractId(), redirectAttributes);
        }
        contract.setStatus(prevContract.getStatus());

        if (bindingResult.hasErrors()) {
            List<Customer> customers;
            if (AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
                customers = customerService.findAll();
            } else {
                customers = customerService.findByUserId(userId);
            }

            List<File> tempFiles = originalContract.getFiles();

            List<Attachment> attachments = new ArrayList<>();
            for (File file : tempFiles) {
                String base64Data = Base64.getEncoder().encodeToString(file.getFileData());
                Attachment attachment = new Attachment(file.getFileName(), base64Data, file.getFileType());
                attachments.add(attachment);
            }

            List<GoogleDriveFolder> folders = null;

            boolean hasGoogleDriveAccess = false;
            if (!(authentication instanceof UsernamePasswordAuthenticationToken) && googleDriveApiService != null) {
                OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
                List<GoogleDriveFile> googleDriveFiles = originalContract.getGoogleDriveFiles();
                try {
                    hasGoogleDriveAccess = authenticationUtils.checkIfAppHasAccess(GoogleAccessService.SCOPE_DRIVE, oAuthUser);
                    if (hasGoogleDriveAccess) {
                        folders = googleDriveApiService.listFolders(oAuthUser);
                    }

                    fileUtil.updateFilesBasedOnGoogleDriveFiles(oAuthUser, googleDriveFiles, originalContract);

                } catch (IOException | GeneralSecurityException e) {
                    throw new RuntimeException(e);
                }
            }

            model.addAttribute("customers", customers);
            model.addAttribute("folders", folders);
            model.addAttribute("attachments", attachments);
            model.addAttribute("hasGoogleDriveAccess", hasGoogleDriveAccess);
            return "contract/update";
        }

        contract.setCustomer(customer);
        contract.setGoogleDriveFolderId(folderId);
        contract.setCreatedAt(originalContract.getCreatedAt());

        List<File> oldFiles = fileService.getContractFiles(contract.getContractId());
        List<GoogleDriveFile> oldGoogleDriveFiles = googleDriveFileService.getAllDriveFileByContactId(contract.getContractId());

        ObjectMapper objectMapper = new ObjectMapper();
        List<Attachment> allFiles = objectMapper.readValue(files, new TypeReference<List<Attachment>>() {
        });

        // Kept from the database: a manager who edits a contract does not become its owner
        contract.setUser(originalContract.getUser());
        contract.setLead(originalContract.getLead());

        fileUtil.deleteOldFiles(oldFiles, contract);
        if (!(authentication instanceof UsernamePasswordAuthenticationToken)) {
            fileUtil.deleteGoogleDriveFiles(oldGoogleDriveFiles, authentication);
        }

        fileUtil.saveFiles(allFiles, contract);
        if (!(authentication instanceof UsernamePasswordAuthenticationToken) && contract.getGoogleDrive() && googleDriveApiService != null) {
            OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
            try {
                if (folderId != null && !folderId.isEmpty()) {
                    googleDriveApiService.checkFolderExists(oAuthUser, folderId);
                }
            } catch (IOException | GeneralSecurityException e) {
                return "error/500";
            }
            fileUtil.saveGoogleDriveFiles(authentication, allFiles, folderId, contract);
        }


        Contract currentContract = contractService.saveEdited(contract, userId);
        List<String> properties = DatabaseUtil.getColumnNames(entityManager, Contract.class);
        Map<String, Pair<String, String>> changes = LogEntityChanges.trackChanges(originalContract, currentContract, properties);

        boolean isGoogleUser = !(authentication instanceof UsernamePasswordAuthenticationToken);

        if (isGoogleUser && googleGmailApiService != null) {
            OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
            if (oAuthUser.getGrantedScopes().contains(GoogleAccessService.SCOPE_GMAIL)) {
                try {
                    processEmailSettingsChanges(changes, userId, oAuthUser, customer);
                } catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException e) {
                    throw new RuntimeException(e);
                }
            }
        }
        return "redirect:/employee/contract/my-contracts";
    }

    private static String cannotEdit(int id, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute("errorMessage", "This contract cannot be edited in its current status.");
        return "redirect:/employee/contract/show-details/" + id;
    }

    @PostMapping("/delete/{id}")
    public String deleteLead(@PathVariable("id") int id, Authentication authentication) {
        Contract contract = contractService.findByContractId(id);

        User employee = contract.getUser();
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);
        if (loggedInUser.isInactiveUser()) {
            return "error/account-inactive";
        }
        if (!AuthorizationUtil.checkIfUserAuthorized(employee, loggedInUser)) {
            return "error/access-denied";
        }

        contractService.delete(contract);
        return "redirect:/employee/contract/my-contracts";
    }

    private void processEmailSettingsChanges(Map<String, Pair<String, String>> changes, int userId, OAuthUser oAuthUser,
                                             Customer customer) throws NoSuchMethodException, IllegalAccessException, InvocationTargetException {
        for (Map.Entry<String, Pair<String, String>> entry : changes.entrySet()) {
            String property = entry.getKey();
            String propertyName = StringUtils.replaceCharToCamelCase(property, '_');
            propertyName = StringUtils.replaceCharToCamelCase(propertyName, ' ');

            String prevState = entry.getValue().getFirst();
            String nextState = entry.getValue().getSecond();

            ContractEmailSettings contractEmailSettings = contractEmailSettingsService.findByUserId(userId);
            CustomerLoginInfo customerLoginInfo = customer.getCustomerLoginInfo();
            ContractEmailSettings customerContractEmailSettings = contractEmailSettingsService.findByCustomerId(customerLoginInfo.getId());
            if (contractEmailSettings != null) {
                String getterMethodName = "get" + StringUtils.capitalizeFirstLetter(propertyName);
                Method getterMethod = ContractEmailSettings.class.getMethod(getterMethodName);
                Boolean propertyValue = (Boolean) getterMethod.invoke(contractEmailSettings);

                Boolean isCustomerLikeToGetNotified = true;
                if (customerContractEmailSettings != null) {
                    isCustomerLikeToGetNotified = (Boolean) getterMethod.invoke(customerContractEmailSettings);
                }

                if (isCustomerLikeToGetNotified != null && propertyValue != null && propertyValue && isCustomerLikeToGetNotified) {
                    String emailTemplateGetterMethodName = "get" + StringUtils.capitalizeFirstLetter(propertyName) + "EmailTemplate";

                    Method emailTemplateGetterMethod = ContractEmailSettings.class.getMethod(emailTemplateGetterMethodName);
                    EmailTemplate emailTemplate = (EmailTemplate) emailTemplateGetterMethod.invoke(contractEmailSettings);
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
