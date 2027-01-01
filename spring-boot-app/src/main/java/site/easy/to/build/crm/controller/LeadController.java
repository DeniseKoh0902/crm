package site.easy.to.build.crm.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Nullable;
import jakarta.persistence.EntityManager;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.util.Pair;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import site.easy.to.build.crm.entity.*;
import site.easy.to.build.crm.entity.settings.LeadEmailSettings;
import site.easy.to.build.crm.google.model.calendar.EventDisplay;
import site.easy.to.build.crm.google.model.drive.GoogleDriveFolder;
import site.easy.to.build.crm.google.model.gmail.Attachment;
import site.easy.to.build.crm.google.service.acess.GoogleAccessService;
import site.easy.to.build.crm.google.service.calendar.GoogleCalendarApiService;
import site.easy.to.build.crm.google.service.drive.GoogleDriveApiService;
import site.easy.to.build.crm.google.service.gmail.GoogleGmailApiService;
import site.easy.to.build.crm.service.contract.ContractService;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.drive.GoogleDriveFileService;
import site.easy.to.build.crm.service.file.FileService;
import site.easy.to.build.crm.service.lead.LeadActionService;
import site.easy.to.build.crm.service.lead.LeadService;
import site.easy.to.build.crm.service.settings.LeadEmailSettingsService;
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
@RequestMapping("/employee/lead")
public class LeadController {

    private final LeadService leadService;
    private final AuthenticationUtils authenticationUtils;
    private final UserService userService;
    private final CustomerService customerService;
    private final LeadActionService leadActionService;
    private final GoogleCalendarApiService googleCalendarApiService;
    private final FileService fileService;
    private final GoogleDriveApiService googleDriveApiService;
    private final GoogleDriveFileService googleDriveFileService;
    private final FileUtil fileUtil;
    private final LeadEmailSettingsService leadEmailSettingsService;
    private final GoogleGmailApiService googleGmailApiService;
    private final EntityManager entityManager;
    private final ContractService contractService;

    // Module 2 fields as named by DatabaseUtil. They have no email settings, so they are not tracked for emails.
    private static final List<String> PIPELINE_PROPERTIES = List.of("pipeline stage", "lead score", "score updated at",
            "lost reason", "estimated value", "expected close date");

    @Autowired
    public LeadController(LeadService leadService, AuthenticationUtils authenticationUtils, UserService userService, CustomerService customerService,
                          LeadActionService leadActionService, GoogleCalendarApiService googleCalendarApiService, FileService fileService,
                          GoogleDriveApiService googleDriveApiService, GoogleDriveFileService googleDriveFileService, FileUtil fileUtil,
                          LeadEmailSettingsService leadEmailSettingsService, GoogleGmailApiService googleGmailApiService, EntityManager entityManager,
                          ContractService contractService) {
        this.leadService = leadService;
        this.authenticationUtils = authenticationUtils;
        this.userService = userService;
        this.customerService = customerService;
        this.leadActionService = leadActionService;
        this.googleCalendarApiService = googleCalendarApiService;
        this.fileService = fileService;
        this.googleDriveApiService = googleDriveApiService;
        this.googleDriveFileService = googleDriveFileService;
        this.fileUtil = fileUtil;
        this.leadEmailSettingsService = leadEmailSettingsService;
        this.googleGmailApiService = googleGmailApiService;
        this.entityManager = entityManager;
        this.contractService = contractService;
    }

    // Only the system sets these fields, so values sent by the browser are ignored.
    @InitBinder("lead")
    public void ignorePipelineFields(WebDataBinder binder) {
        binder.setDisallowedFields("pipelineStage", "leadScore", "scoreUpdatedAt", "lostReason");
    }

    @GetMapping("/show/{id}")
    public String showDetails(@PathVariable("id") int id, Model model, Authentication authentication) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);
        if(loggedInUser.isInactiveUser()) {
            return "error/account-inactive";
        }

        Lead lead = leadService.findByLeadId(id);

        if(lead == null) {
            return  "error/not-found";
        }
        if(!AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER") && !isAssignedTo(lead, loggedInUser)) {
            return "error/access-denied";
        }

        EventDisplay eventDisplay = null;
        String eventId = lead.getMeetingId();
        List<File> files = fileService.findByLeadId(id);
        List<Attachment> attachments = new ArrayList<>();
        for (File file : files) {
            String base64Data = Base64.getEncoder().encodeToString(file.getFileData());
            Attachment attachment = new Attachment(file.getFileName(), base64Data, file.getFileType());
            attachments.add(attachment);
        }
        if (!(authentication instanceof UsernamePasswordAuthenticationToken) && eventId != null && !eventId.isEmpty() && googleCalendarApiService != null) {
            OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
            try {
                eventDisplay = googleCalendarApiService.getEvent("primary", oAuthUser, eventId);
            } catch (IOException | GeneralSecurityException e) {
                throw new RuntimeException(e);
            }
        }

        model.addAttribute("lead", lead);
        model.addAttribute("event", eventDisplay);
        model.addAttribute("history", leadActionService.history(id));
        model.addAttribute("contract", contractService.findByLeadId(id));
        model.addAttribute("attachments", attachments);
        return "lead/show-details";
    }

    @GetMapping("/assigned-leads")
    public String showAssignedEmployeeLeads(Authentication authentication, Model model) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        List<Lead> leads = leadService.findAssignedLeads(userId);
        model.addAttribute("leads", leads);
        return "lead/show-my-leads";
    }

    @GetMapping("/created-leads")
    public String showCreatedEmployeeLeads(Authentication authentication, Model model) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        List<Lead> leads = leadService.findCreatedLeads(userId);
        model.addAttribute("leads", leads);
        return "lead/show-my-leads";
    }

    @GetMapping("/manager/all-leads")
    public String showAllLeads(Model model) {
        List<Lead> leads = leadService.findAll();
        model.addAttribute("leads", leads);
        return "lead/show-my-leads";
    }

    @PostMapping("/upload")
    public ResponseEntity<Void> uploadAttachment() {
        // Simulate a successful file upload by returning a 200 OK response
        return ResponseEntity.ok().build();
    }

    @GetMapping("/create")
    public String showCreatingForm(Model model, Authentication authentication) {
        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User user = userService.findById(userId);
        if(user.isInactiveUser()) {
            return "error/account-inactive";
        }
        populateModelAttributes(model, authentication, user);
        model.addAttribute("lead", new Lead());
        return "lead/create-lead";
    }

    @PostMapping("/create")
    public String createLead(@ModelAttribute("lead") @Validated Lead lead, BindingResult bindingResult,
                             @RequestParam("customerId") int customerId, @RequestParam("employeeId") int employeeId,
                             Authentication authentication, @RequestParam("allFiles")@Nullable String files,
                             @RequestParam("folderId") @Nullable String folderId, Model model) throws JsonProcessingException {

        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User manager = userService.findById(userId);
        if(manager.isInactiveUser()) {
            return "error/account-inactive";
        }

        if(bindingResult.hasErrors()) {
            User user = userService.findById(userId);
            populateModelAttributes(model, authentication, user);
            return "lead/create-lead";
        }

        User employee = userService.findById(employeeId);
        Customer customer = customerService.findByCustomerId(customerId);
        if(AuthorizationUtil.hasRole(authentication, "ROLE_EMPLOYEE") && (employee.getId() != userId)) {
            return "error/500";
        }
        lead.setCustomer(customer);
        lead.setEmployee(employee);
        lead.setManager(manager);
        lead.setGoogleDriveFolderId(folderId);
        lead.setCreatedAt(LocalDateTime.now());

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

        Lead createdLead = leadService.save(lead);
        fileUtil.saveFiles(allFiles, createdLead);

        if (lead.getGoogleDrive() != null) {
            fileUtil.saveGoogleDriveFiles(authentication, allFiles, folderId, createdLead);
        }

        if (lead.getStatus().equals("meeting-to-schedule")) {
            return "redirect:/employee/calendar/create-event?leadId=" + lead.getLeadId();
        }
        if(AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
            return "redirect:/employee/lead/created-leads";
        }
        return "redirect:/employee/lead/assigned-leads";
    }

    @GetMapping("/update/{id}")
    public String showUpdatingForm(Model model, @PathVariable("id") int id, Authentication authentication) {

        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);
        if(loggedInUser.isInactiveUser()) {
            return "error/account-inactive";
        }

        Lead lead = leadService.findByLeadId(id);

        if(lead == null) {
            return "error/not-found";
        }

        User employee = lead.getEmployee();
        if(!isAssignedTo(lead, loggedInUser) && !AuthorizationUtil.hasRole(authentication,"ROLE_MANAGER")) {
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
            if(!Objects.equals(employee.getId(), lead.getManager().getId())) {
                customers.add(lead.getCustomer());
            } else {
                customers = customerService.findByUserId(loggedInUser.getId());
            }
        }


        List<File> files = lead.getFiles();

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
            List<GoogleDriveFile> googleDriveFiles = lead.getGoogleDriveFiles();
            try {
                hasGoogleDriveAccess = authenticationUtils.checkIfAppHasAccess(GoogleAccessService.SCOPE_DRIVE, oAuthUser);
                if (hasGoogleDriveAccess) {
                    folders = googleDriveApiService.listFolders(oAuthUser);
                }

                // Check if the file got deleted using his Google Drive
                fileUtil.updateFilesBasedOnGoogleDriveFiles(oAuthUser,googleDriveFiles,lead);

            } catch (IOException | GeneralSecurityException e) {
                throw new RuntimeException(e);
            }
        }

        model.addAttribute("lead", lead);
        model.addAttribute("employees", employees);
        model.addAttribute("customers", customers);
        model.addAttribute("attachments", attachments);
        model.addAttribute("folders", folders);
        model.addAttribute("hasGoogleDriveAccess",hasGoogleDriveAccess);
        return "lead/update-lead";
    }

    @PostMapping("/update")
    public String updateLead(@ModelAttribute("lead") @Validated Lead lead, BindingResult bindingResult, @RequestParam("customerId") int customerId,
                             @RequestParam("employeeId") int employeeId, Authentication authentication, Model model,
                             @RequestParam("allFiles") @Nullable String files, @RequestParam("folderId") @Nullable String folderId) throws JsonProcessingException {

        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);
        if(loggedInUser.isInactiveUser()) {
            return "error/account-inactive";
        }
        Lead currLead = leadService.findByLeadId(lead.getLeadId());
        if(currLead == null) {
            return "error/500";
        }
        if(!AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER") && !isAssignedTo(currLead, loggedInUser)) {
            return "error/access-denied";
        }

        User manager = currLead.getManager();
        User employee = userService.findById(employeeId);
        Customer customer = customerService.findByCustomerId(customerId);
        if(employee == null || manager == null || customer == null) {
            return "error/500";
        }

        //check in case the employee created a lead for him/her self,
        // they won't be able to assign lead for customer that isn't created themselves
        if(manager.getId() == employeeId) {
            if (!AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER") && customer.getUser().getId() != userId) {
                return "error/500";
            }
        } else {
            if(!AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER") && currLead.getCustomer().getCustomerId() != customerId) {
                return "error/500";
            }
        }

        if(AuthorizationUtil.hasRole(authentication, "ROLE_EMPLOYEE") && employee.getId() != userId) {
            return "error/500";
        }

        if(bindingResult.hasErrors()) {
            List<User> employees = new ArrayList<>();
            List<Customer> customers = new ArrayList<>();

            if(AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
                employees = userService.findAll();
                customers = customerService.findAll();
            } else {
                employees.add(loggedInUser);
                //In case Employee's manager assign lead for the employee with a customer that's not created by this employee
                //As a result of that the employee mustn't change the customer
                if(!Objects.equals(employee.getId(), manager.getId())) {
                    customers.add(currLead.getCustomer());
                } else {
                    customers = customerService.findByUserId(loggedInUser.getId());
                }
            }
            Lead tempLead = leadService.findByLeadId(lead.getLeadId());
            lead.setEmployee(tempLead.getEmployee());
            lead.setManager(tempLead.getManager());
            lead.setLeadActions(tempLead.getLeadActions());
            lead.setCustomer(tempLead.getCustomer());
            List<File> filesArray = tempLead.getFiles();

            List<Attachment> attachments = new ArrayList<>();
            for (File file : filesArray) {
                String base64Data = Base64.getEncoder().encodeToString(file.getFileData());
                Attachment attachment = new Attachment(file.getFileName(), base64Data, file.getFileType());
                attachments.add(attachment);
            }

            List<GoogleDriveFolder> folders = null;

            boolean hasGoogleDriveAccess = false;
            if (!(authentication instanceof UsernamePasswordAuthenticationToken) && googleDriveApiService != null) {
                OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
                List<GoogleDriveFile> googleDriveFiles = tempLead.getGoogleDriveFiles();
                try {
                    hasGoogleDriveAccess = authenticationUtils.checkIfAppHasAccess(GoogleAccessService.SCOPE_DRIVE, oAuthUser);
                    if (hasGoogleDriveAccess) {
                        folders = googleDriveApiService.listFolders(oAuthUser);
                    }

                    // Check if the file got deleted using his Google Drive
                    fileUtil.updateFilesBasedOnGoogleDriveFiles(oAuthUser,googleDriveFiles,tempLead);

                } catch (IOException | GeneralSecurityException e) {
                    throw new RuntimeException(e);
                }
            }
            model.addAttribute("employees", employees);
            model.addAttribute("customers", customers);
            model.addAttribute("attachments", attachments);
            model.addAttribute("folders", folders);
            model.addAttribute("hasGoogleDriveAccess",hasGoogleDriveAccess);
            return "lead/update-lead";
        }

        Lead prevLead = leadService.findByLeadId(lead.getLeadId());
        Lead originalLead = new Lead();
        BeanUtils.copyProperties(prevLead,originalLead);
        List<File> oldFiles = fileService.findByLeadId(lead.getLeadId());
        List<GoogleDriveFile> oldGoogleDriveFiles = new ArrayList<>();
        if(googleDriveFileService != null) {
            oldGoogleDriveFiles = googleDriveFileService.getAllDriveFileByLeadId(lead.getLeadId());
        }

        ObjectMapper objectMapper = new ObjectMapper();
        List<Attachment> allFiles = objectMapper.readValue(files, new TypeReference<List<Attachment>>() {
        });

        lead.setCustomer(customer);
        lead.setEmployee(employee);
        lead.setManager(manager);
        lead.setGoogleDriveFolderId(folderId);
        lead.setCreatedAt(originalLead.getCreatedAt());
        // These fields are not on the form, so keep the stored values
        lead.setPipelineStage(originalLead.getPipelineStage());
        lead.setLeadScore(originalLead.getLeadScore());
        lead.setScoreUpdatedAt(originalLead.getScoreUpdatedAt());
        lead.setLostReason(originalLead.getLostReason());
        lead.setMeetingId(originalLead.getMeetingId());
        fileUtil.deleteOldFiles(oldFiles, lead);
        if (!(authentication instanceof UsernamePasswordAuthenticationToken) && googleDriveFileService != null) {
            fileUtil.deleteGoogleDriveFiles(oldGoogleDriveFiles, authentication);
        }
        fileUtil.saveFiles(allFiles, lead);
        if(!(authentication instanceof UsernamePasswordAuthenticationToken) && lead.getGoogleDrive() && googleDriveApiService != null) {
            OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
            try {
                if (folderId != null && !folderId.isEmpty()) {
                    googleDriveApiService.checkFolderExists(oAuthUser, folderId);
                }
            } catch (IOException | GeneralSecurityException e) {
                return "error/500";
            }
            fileUtil.saveGoogleDriveFiles(authentication,allFiles,folderId,lead);
        }
        Lead CurrentLead = leadService.save(lead);
        saveLeadActions(lead, originalLead);
        List<String> properties = DatabaseUtil.getColumnNames(entityManager, Lead.class);
        properties.removeAll(PIPELINE_PROPERTIES);
        if(originalLead.getPhone() == null || CurrentLead.getPhone() == null) {
            properties.remove("phone"); // trackChanges does not accept empty (null) values
        }
        Map<String, Pair<String ,String>> changes = LogEntityChanges.trackChanges(originalLead,CurrentLead, properties);

        boolean isGoogleUser = !(authentication instanceof UsernamePasswordAuthenticationToken);

        if(isGoogleUser && googleGmailApiService != null) {
            OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
            if(oAuthUser.getGrantedScopes().contains(GoogleAccessService.SCOPE_GMAIL)) {
                try {
                    processEmailSettingsChanges(changes, userId, oAuthUser, customer);
                } catch (NoSuchMethodException | InvocationTargetException | IllegalAccessException e) {
                    throw new RuntimeException(e);
                }
            }
        }
        return "redirect:/employee/lead/assigned-leads";
    }

    @PostMapping("/delete/{id}")
    public String deleteLead(@PathVariable("id") int id, Authentication authentication, RedirectAttributes redirectAttributes) {
        Lead lead = leadService.findByLeadId(id);

        int userId = authenticationUtils.getLoggedInUserId(authentication);
        User loggedInUser = userService.findById(userId);
        if(loggedInUser.isInactiveUser()) {
            return "error/account-inactive";
        }
        if(!isAssignedTo(lead, loggedInUser)) {
            return "error/access-denied";
        }

        try {
            leadService.delete(lead);
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/employee/lead/show/" + id;
        }
        return "redirect:/employee/lead/created-leads";
    }

    @PostMapping("/save-attachment/ajax")
    @ResponseBody
    public ResponseEntity<String> saveAttachmentAjax(Authentication authentication) {
        return ResponseEntity.ok("success");
    }

    @PostMapping("/drive/ajax-create")
    @ResponseBody
    public ResponseEntity<Map<String, String>> createGoogleDriveFolder(Authentication authentication, @RequestParam("folderName") String folderName) {
        OAuthUser oAuthUser = authenticationUtils.getOAuthUserFromAuthentication(authentication);
        String folderId = null;
        if(googleDriveApiService != null) {
            try {
                folderId = googleDriveApiService.createFolder(oAuthUser, folderName);
            } catch (IOException | GeneralSecurityException e) {
                throw new RuntimeException(e);
            }
        }
        Map<String, String> response = new HashMap<>();
        response.put("folderId", folderId);
        response.put("folderName", folderName);
        return ResponseEntity.ok(response);
    }

    // An unassigned lead belongs to nobody, so employees are denied
    private boolean isAssignedTo(Lead lead, User user) {
        return lead.getEmployee() != null && AuthorizationUtil.checkIfUserAuthorized(lead.getEmployee(), user);
    }

    private StringBuilder getChanges(Lead prevLead, Lead lead) {
        StringBuilder changes = new StringBuilder();
        if (!prevLead.getName().equals(lead.getName())) {
            changes.append("The lead's name changes from ").append(prevLead.getName()).append(" To ").append(lead.getName()).append('.');
        }
        String prevPhone = StringUtils.isEmpty(prevLead.getPhone()) ? "(none)" : prevLead.getPhone();
        String phone = StringUtils.isEmpty(lead.getPhone()) ? "(none)" : lead.getPhone();
        if (!prevPhone.equals(phone)) {
            changes.append("The lead's phone changes from ").append(prevPhone).append(" To ").append(phone).append('.');
        }
        if (!Objects.equals(prevLead.getEmployee(), lead.getEmployee())) {
            String prevEmployee = prevLead.getEmployee() == null ? "(none)" : prevLead.getEmployee().getUsername();
            changes.append("The lead's employee changes from ").append(prevEmployee).append(" To ").append(lead.getEmployee().getUsername()).append('.');
        }
        if (!prevLead.getCustomer().equals(lead.getCustomer())) {
            changes.append("The lead's customer changes from ").append(prevLead.getCustomer().getName()).append(" To ").append(lead.getCustomer().getName()).append('.');
        }
        return changes;
    }

    private void saveLeadActions(Lead lead, Lead prevLead) {
        StringBuilder changes = getChanges(prevLead, lead);
        List<LeadAction> leadActions = new ArrayList<>();
        if (!changes.isEmpty()) {
            LeadAction leadAction = new LeadAction();
            leadAction.setLead(lead);
            leadAction.setTimestamp(LocalDateTime.now());
            // The action column holds at most 255 characters
            leadAction.setAction(changes.substring(0, Math.min(changes.length(), 255)));
            leadActions.add(leadAction);
            leadActionService.save(leadAction);
        }
        lead.setLeadActions(leadActions);
    }

    public void processEmailSettingsChanges(Map<String, Pair<String, String>> changes, int userId, OAuthUser oAuthUser,
                                            Customer customer) throws NoSuchMethodException, IllegalAccessException, InvocationTargetException {
        for (Map.Entry<String, Pair<String, String>> entry : changes.entrySet()) {
            String property = entry.getKey();
            String propertyName = StringUtils.replaceCharToCamelCase(property, '_');
            propertyName = StringUtils.replaceCharToCamelCase(propertyName, ' ');

            String prevState = entry.getValue().getFirst();
            String nextState = entry.getValue().getSecond();

            LeadEmailSettings leadEmailSettings = leadEmailSettingsService.findByUserId(userId);

            CustomerLoginInfo customerLoginInfo = customer.getCustomerLoginInfo();
            LeadEmailSettings customerLeadEmailSettings = leadEmailSettingsService.findByCustomerId(customerLoginInfo.getId());

            if (leadEmailSettings != null) {
                String getterMethodName = "get" + StringUtils.capitalizeFirstLetter(propertyName);
                Method getterMethod = LeadEmailSettings.class.getMethod(getterMethodName);
                Boolean propertyValue = (Boolean) getterMethod.invoke(leadEmailSettings);

                Boolean isCustomerLikeToGetNotified = true;
                if(customerLeadEmailSettings != null) {
                    isCustomerLikeToGetNotified = (Boolean) getterMethod.invoke(customerLeadEmailSettings);
                }

                if (isCustomerLikeToGetNotified != null && propertyValue != null && propertyValue && isCustomerLikeToGetNotified) {
                    String emailTemplateGetterMethodName = "get" + StringUtils.capitalizeFirstLetter(propertyName) + "EmailTemplate";
                    Method emailTemplateGetterMethod = LeadEmailSettings.class.getMethod(emailTemplateGetterMethodName);
                    EmailTemplate emailTemplate = (EmailTemplate) emailTemplateGetterMethod.invoke(leadEmailSettings);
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

    private void populateModelAttributes(Model model, Authentication authentication, User loggedInUser) {
        List<User> employees = new ArrayList<>();
        List<Customer> customers;

        List<Attachment> attachments = new ArrayList<>();

        if(AuthorizationUtil.hasRole(authentication, "ROLE_MANAGER")) {
            employees = userService.findAll();
            customers = customerService.findAll();
        } else {
            employees.add(loggedInUser);
            customers = customerService.findByUserId(loggedInUser.getId());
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

        model.addAttribute("employees", employees);
        model.addAttribute("customers", customers);
        model.addAttribute("attachments", attachments);
        model.addAttribute("folders", folders);
        model.addAttribute("hasGoogleDriveAccess", hasGoogleDriveAccess);
    }
}
