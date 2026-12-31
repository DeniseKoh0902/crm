package site.easy.to.build.crm.service.campaign;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import site.easy.to.build.crm.entity.*;
import site.easy.to.build.crm.repository.CampaignRepository;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.email.EmailTemplateService;
import site.easy.to.build.crm.service.segment.CustomerSegmentService;
import site.easy.to.build.crm.service.user.UserService;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class CampaignServiceImpl implements CampaignService {

    static final String NAME_LENGTH = "Campaign name must be 3 to 100 characters.";
    static final String NAME_USED = "A campaign with this name already exists.";
    static final String SUBJECT_LENGTH = "Email subject must be 1 to 150 characters.";
    static final String TEMPLATE_REQUIRED = "Please select an email template.";
    static final String SEGMENT_REQUIRED = "Please select a customer segment.";
    static final String NOT_DRAFT = "Only a draft campaign can be edited.";
    static final String SAVE_FAILED = "The template or segment was just deleted. Please choose again.";

    private final CampaignRepository campaignRepository;
    private final EmailTemplateService emailTemplateService;
    private final CustomerSegmentService customerSegmentService;
    private final CustomerService customerService;
    private final UserService userService;

    public CampaignServiceImpl(CampaignRepository campaignRepository, EmailTemplateService emailTemplateService,
                               CustomerSegmentService customerSegmentService, CustomerService customerService,
                               UserService userService) {
        this.campaignRepository = campaignRepository;
        this.emailTemplateService = emailTemplateService;
        this.customerSegmentService = customerSegmentService;
        this.customerService = customerService;
        this.userService = userService;
    }

    @Override
    public List<Campaign> findCampaigns(int userId, boolean manager) {
        return manager ? campaignRepository.findAllByOrderByCreatedAtDesc()
                : campaignRepository.findByCreatedBy_IdOrderByCreatedAtDesc(userId);
    }

    @Override
    public Campaign findCampaign(int campaignId, int userId, boolean manager) {
        Campaign campaign = campaignRepository.findById(campaignId).orElseThrow();
        if (!manager && !campaign.getCreatedBy().getId().equals(userId)) {
            throw new AccessDeniedException("This campaign belongs to another employee.");
        }
        return campaign;
    }

    @Override
    public List<EmailTemplate> findTemplates(Integer campaignId, int userId, boolean manager) {
        if (manager) {
            return emailTemplateService.getAllTemplates();
        }
        List<EmailTemplate> templates = new ArrayList<>(emailTemplateService.findByUserId(userId));
        if (campaignId != null) {
            // A manager may have chosen a template that is not the employee's own.
            EmailTemplate current = findCampaign(campaignId, userId, false).getTemplate();
            if (templates.stream().noneMatch(t -> t.getTemplateId().equals(current.getTemplateId()))) {
                templates.add(current);
            }
        }
        return templates;
    }

    @Override
    @Transactional
    public Campaign saveDraft(CampaignForm form, int userId, boolean manager) {
        Campaign campaign = form.getId() == null
                ? new Campaign(userService.findById(userId), LocalDateTime.now())
                : findCampaign(form.getId(), userId, manager);
        if (campaign.getStatus() != CampaignStatus.DRAFT) {
            throw new IllegalStateException(NOT_DRAFT);
        }

        Map<String, String> errors = new LinkedHashMap<>();
        String name = clean(form.getName());
        String subject = clean(form.getSubject());
        if (name.length() < 3 || name.length() > 100) {
            errors.put("name", NAME_LENGTH);
        } else {
            Campaign sameName = campaignRepository.findByNameIgnoreCase(name);
            if (sameName != null && !sameName.getId().equals(form.getId())) {
                errors.put("name", NAME_USED);
            }
        }
        if (subject.isEmpty() || subject.length() > 150) {
            errors.put("subject", SUBJECT_LENGTH);
        }
        EmailTemplate template = checkTemplate(form, userId, manager, errors);
        Segment segment = checkSegment(form, errors);
        if (!errors.isEmpty()) {
            throw new CampaignValidationException(errors);
        }

        campaign.setName(name);
        campaign.setSubject(subject);
        campaign.setTemplate(template);
        campaign.setSegment(segment);
        try {
            return campaignRepository.saveAndFlush(campaign);
        } catch (DataIntegrityViolationException e) {
            // Someone else changed the data after the checks above.
            boolean sameName = String.valueOf(e.getMostSpecificCause().getMessage()).contains("uk_campaign_name");
            throw new CampaignValidationException(sameName ? Map.of("name", NAME_USED) : Map.of("template", SAVE_FAILED));
        }
    }

    @Override
    public CampaignPreview preview(CampaignForm form, int userId, boolean manager) {
        Map<String, String> errors = new LinkedHashMap<>();
        EmailTemplate template = checkTemplate(form, userId, manager, errors);
        Segment segment = checkSegment(form, errors);
        if (!errors.isEmpty()) {
            throw new CampaignValidationException(errors);
        }
        List<Customer> recipients;
        try {
            recipients = findRecipients(segment.getId());
        } catch (DataAccessException e) {
            throw new CampaignValidationException(Map.of("segment", SEGMENTS_UNAVAILABLE));
        }
        if (recipients.isEmpty()) {
            return null;
        }
        Customer first = recipients.get(0);
        return new CampaignPreview(first, CampaignPlaceholders.fill(template.getContent(), first));
    }

    @Override
    public List<Customer> findRecipients(int segmentId) {
        Set<Integer> ids = new HashSet<>(customerSegmentService.findCustomerIds(segmentId));
        Set<String> emails = new HashSet<>();
        return customerService.findAll().stream()
                .filter(c -> ids.contains(c.getCustomerId()))
                .filter(c -> c.getEmail() != null && !c.getEmail().isBlank())
                .filter(c -> emails.add(c.getEmail().trim().toLowerCase(Locale.ROOT)))
                .toList();
    }

    @Override
    public boolean usesTemplate(int templateId) {
        return campaignRepository.existsByTemplate_TemplateId(templateId);
    }

    private EmailTemplate checkTemplate(CampaignForm form, int userId, boolean manager, Map<String, String> errors) {
        EmailTemplate template = findTemplates(form.getId(), userId, manager).stream()
                .filter(t -> t.getTemplateId().equals(form.getTemplateId())).findFirst().orElse(null);
        if (template == null) {
            errors.put("template", TEMPLATE_REQUIRED);
            return null;
        }
        String unknown = CampaignPlaceholders.findUnknown(template.getContent());
        if (unknown != null) {
            errors.put("template", "Unknown placeholder {{" + unknown + "}}. Allowed: {{name}}, {{email}}, {{city}}, {{country}}.");
        }
        return template;
    }

    private Segment checkSegment(CampaignForm form, Map<String, String> errors) {
        Segment segment;
        try {
            segment = form.getSegmentId() == null ? null : customerSegmentService.findById(form.getSegmentId());
        } catch (DataAccessException e) {
            errors.put("segment", SEGMENTS_UNAVAILABLE);
            return null;
        }
        if (segment == null) {
            errors.put("segment", SEGMENT_REQUIRED);
        }
        return segment;
    }

    /** Trims, and turns line breaks into spaces because a subject must be one line. */
    private static String clean(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").trim();
    }
}
