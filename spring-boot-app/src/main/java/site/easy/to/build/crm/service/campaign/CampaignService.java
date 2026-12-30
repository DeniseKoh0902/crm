package site.easy.to.build.crm.service.campaign;

import site.easy.to.build.crm.entity.Campaign;
import site.easy.to.build.crm.entity.Customer;
import site.easy.to.build.crm.entity.EmailTemplate;

import java.util.List;

/**
 * Module 5: UC-21 Create Campaign from Template and UC-22 Target Audience by Segment.
 * Employees work with their own campaigns and templates; managers with all of them.
 */
public interface CampaignService {

    /** Shown when Module 1's segment service fails (UC-22). */
    String SEGMENTS_UNAVAILABLE = "Customer segments are not available right now. Please try again later.";

    /** Newest first. */
    List<Campaign> findCampaigns(int userId, boolean manager);

    /**
     * @throws java.util.NoSuchElementException if the campaign does not exist
     * @throws org.springframework.security.access.AccessDeniedException if it belongs to someone else
     */
    Campaign findCampaign(int campaignId, int userId, boolean manager);

    /** Templates the user can choose. For an edit, includes the one the campaign already uses. */
    List<EmailTemplate> findTemplates(Integer campaignId, int userId, boolean manager);

    /**
     * Saves a new draft, or changes an existing one if the form has an id.
     * @throws CampaignValidationException if a field is not valid
     * @throws IllegalStateException if the campaign is not a draft any more
     */
    Campaign saveDraft(CampaignForm form, int userId, boolean manager);

    /**
     * The email as the first recipient will see it, or null if the segment has no recipients.
     * @throws CampaignValidationException if the template or segment is missing or not valid
     */
    CampaignPreview preview(CampaignForm form, int userId, boolean manager);

    /** Customers in the segment now, without blank or repeated email addresses (UC-22). */
    List<Customer> findRecipients(int segmentId);

    /** True if a campaign uses the template, so the template must not be deleted. */
    boolean usesTemplate(int templateId);
}
