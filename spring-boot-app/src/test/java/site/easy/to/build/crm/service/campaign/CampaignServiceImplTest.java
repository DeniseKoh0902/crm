package site.easy.to.build.crm.service.campaign;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import site.easy.to.build.crm.entity.*;
import site.easy.to.build.crm.repository.CampaignRepository;
import site.easy.to.build.crm.service.customer.CustomerService;
import site.easy.to.build.crm.service.email.EmailTemplateService;
import site.easy.to.build.crm.service.segment.CustomerSegmentService;
import site.easy.to.build.crm.service.user.UserService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Unit tests for Module 5, UC-21 and UC-22 (no database needed). */
class CampaignServiceImplTest {

    private static final int OWNER = 2;

    private CampaignRepository repository;
    private EmailTemplateService templates;
    private CustomerSegmentService segments;
    private CustomerService customers;
    private CampaignServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(CampaignRepository.class);
        templates = mock(EmailTemplateService.class);
        segments = mock(CustomerSegmentService.class);
        customers = mock(CustomerService.class);
        UserService users = mock(UserService.class);
        service = new CampaignServiceImpl(repository, templates, segments, customers, users);

        when(users.findById(OWNER)).thenReturn(user(OWNER));
        when(templates.findByUserId(OWNER)).thenReturn(List.of(template(5, "Hi {{name}}")));
        when(templates.getAllTemplates()).thenReturn(List.of(template(5, "Hi {{name}}"), template(6, "Other")));
        Segment segment = new Segment();
        segment.setId(9);
        when(segments.findById(9)).thenReturn(segment);
        when(repository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    // ---- UC-21 save ----

    @Test
    void savesADraftWithTemplateSegmentAndOwner() {
        Campaign saved = service.saveDraft(form("  New Year  ", " Big\r\nsale "), OWNER, false);

        assertThat(saved.getName()).isEqualTo("New Year");
        assertThat(saved.getSubject()).isEqualTo("Big sale");
        assertThat(saved.getStatus()).isEqualTo(CampaignStatus.DRAFT);
        assertThat(saved.getTemplate().getTemplateId()).isEqualTo(5);
        assertThat(saved.getSegment().getId()).isEqualTo(9);
        assertThat(saved.getCreatedBy().getId()).isEqualTo(OWNER);
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @Test
    void reportsEveryWrongFieldAndDoesNotSave() {
        assertThat(errors(new CampaignForm(null, "ab", " ", null, null))).isEqualTo(Map.of(
                "name", CampaignServiceImpl.NAME_LENGTH, "subject", CampaignServiceImpl.SUBJECT_LENGTH,
                "template", CampaignServiceImpl.TEMPLATE_REQUIRED, "segment", CampaignServiceImpl.SEGMENT_REQUIRED));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void checksTheLengthLimits() {
        assertThat(service.saveDraft(form("abc", "x"), OWNER, false)).isNotNull();
        assertThat(service.saveDraft(form("x".repeat(100), "x".repeat(150)), OWNER, false)).isNotNull();
        assertThat(errors(form("x".repeat(101), "x".repeat(151)))).containsOnlyKeys("name", "subject");
    }

    @Test
    void nameOfAnotherCampaignIsRejectedButOwnNameIsAllowed() {
        Campaign existing = campaign(3, OWNER, CampaignStatus.DRAFT);
        when(repository.findByNameIgnoreCase("Promo")).thenReturn(existing);
        when(repository.findById(3)).thenReturn(Optional.of(existing));

        assertThat(errors(form("Promo", "Hi"))).containsEntry("name", CampaignServiceImpl.NAME_USED);
        assertThat(service.saveDraft(new CampaignForm(3, "Promo", "Hi", 5, 9), OWNER, false).getId()).isEqualTo(3);
    }

    @Test
    void sameNameSavedAtTheSameTimeIsRejected() {
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("x",
                new RuntimeException("Duplicate entry 'Promo' for key 'uk_campaign_name'")));
        assertThat(errors(form("Promo", "Hi"))).containsEntry("name", CampaignServiceImpl.NAME_USED);
    }

    @Test
    void templateWithUnknownPlaceholderIsRejected() {
        when(templates.findByUserId(OWNER)).thenReturn(List.of(template(5, "{{xyz}}")));
        assertThat(errors(form("Promo", "Hi")).get("template")).startsWith("Unknown placeholder {{xyz}}. Allowed: {{name}}");
    }

    @Test
    void employeeCannotUseAnotherEmployeesTemplateButManagerCan() {
        CampaignForm form = new CampaignForm(null, "Promo", "Hi", 6, 9);
        assertThat(errors(form)).containsOnlyKeys("template");
        assertThat(service.saveDraft(form, OWNER, true).getTemplate().getTemplateId()).isEqualTo(6);
    }

    @Test
    void employeeKeepsTheTemplateAManagerChose() {
        Campaign existing = campaign(3, OWNER, CampaignStatus.DRAFT);
        existing.setTemplate(template(6, "Other"));
        when(repository.findById(3)).thenReturn(Optional.of(existing));
        assertThat(service.findTemplates(3, OWNER, false)).extracting(EmailTemplate::getTemplateId).containsExactly(5, 6);
    }

    @Test
    void onlyADraftCanBeEdited() {
        when(repository.findById(3)).thenReturn(Optional.of(campaign(3, OWNER, CampaignStatus.SENT)));
        assertThatThrownBy(() -> service.saveDraft(new CampaignForm(3, "Promo", "Hi", 5, 9), OWNER, false))
                .isInstanceOf(IllegalStateException.class).hasMessage(CampaignServiceImpl.NOT_DRAFT);
    }

    @Test
    void campaignOfAnotherEmployeeIsDenied() {
        when(repository.findById(3)).thenReturn(Optional.of(campaign(3, 99, CampaignStatus.DRAFT)));
        assertThatThrownBy(() -> service.findCampaign(3, OWNER, false)).isInstanceOf(AccessDeniedException.class);
        assertThat(service.findCampaign(3, OWNER, true)).isNotNull();
        assertThatThrownBy(() -> service.findCampaign(4, OWNER, true)).isInstanceOf(NoSuchElementException.class);
    }

    // ---- UC-21 preview ----

    @Test
    void previewUsesTheFirstRecipient() {
        recipients(customer(1, "Ali", "ali@example.com"), customer(2, "Mei", "mei@example.com"));
        CampaignPreview preview = service.preview(form(null, null), OWNER, false);
        assertThat(preview.recipient().getName()).isEqualTo("Ali");
        assertThat(preview.html()).isEqualTo("Hi Ali");
    }

    @Test
    void previewWithoutRecipientsIsNull() {
        recipients();
        assertThat(service.preview(form(null, null), OWNER, false)).isNull();
    }

    // ---- UC-22 ----

    @Test
    void recipientsAreInTheSegmentWithOneUsableEmailEach() {
        when(segments.findCustomerIds(9)).thenReturn(List.of(1, 2, 3, 4));
        when(customers.findAll()).thenReturn(List.of(customer(1, "Ali", "ali@example.com"), customer(2, "No email", null),
                customer(3, "Blank", " "), customer(4, "Same email", " ALI@example.com"), customer(5, "Other segment", "x@example.com")));
        assertThat(service.findRecipients(9)).extracting(Customer::getCustomerId).containsExactly(1);
    }

    @Test
    void segmentServiceFailureIsShownBesideTheSegment() {
        when(segments.findCustomerIds(9)).thenThrow(new DataAccessResourceFailureException("x"));
        assertThatThrownBy(() -> service.preview(form(null, null), OWNER, false))
                .isInstanceOf(CampaignValidationException.class).hasMessage(CampaignService.SEGMENTS_UNAVAILABLE);

        when(segments.findById(9)).thenThrow(new DataAccessResourceFailureException("x"));
        assertThat(errors(form("Promo", "Hi"))).isEqualTo(Map.of("segment", CampaignService.SEGMENTS_UNAVAILABLE));
        verify(repository, never()).saveAndFlush(any());
    }

    private Map<String, String> errors(CampaignForm form) {
        return catchThrowableOfType(() -> service.saveDraft(form, OWNER, false), CampaignValidationException.class).getErrors();
    }

    private void recipients(Customer... list) {
        when(customers.findAll()).thenReturn(List.of(list));
        when(segments.findCustomerIds(9)).thenReturn(List.of(list).stream().map(Customer::getCustomerId).toList());
    }

    private static CampaignForm form(String name, String subject) {
        return new CampaignForm(null, name, subject, 5, 9);
    }

    private static User user(int id) {
        User user = new User();
        user.setId(id);
        return user;
    }

    private static EmailTemplate template(int id, String content) {
        EmailTemplate template = new EmailTemplate("T" + id, content, "{}", null, null);
        template.setTemplateId(id);
        return template;
    }

    private static Campaign campaign(int id, int ownerId, CampaignStatus status) {
        Campaign campaign = new Campaign(user(ownerId), LocalDateTime.now());
        campaign.setId(id);
        campaign.setStatus(status);
        campaign.setTemplate(template(5, "Hi"));
        return campaign;
    }

    private static Customer customer(int id, String name, String email) {
        Customer c = new Customer();
        c.setCustomerId(id);
        c.setName(name);
        c.setEmail(email);
        return c;
    }
}
