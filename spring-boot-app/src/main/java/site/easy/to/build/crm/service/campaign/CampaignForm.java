package site.easy.to.build.crm.service.campaign;

import site.easy.to.build.crm.entity.Campaign;

/** What the employee entered on the campaign page (UC-21). The id is null for a new campaign. */
public class CampaignForm {

    private Integer id;
    private String name;
    private String subject;
    private Integer templateId;
    private Integer segmentId;

    public CampaignForm() {
    }

    public CampaignForm(Integer id, String name, String subject, Integer templateId, Integer segmentId) {
        this.id = id;
        this.name = name;
        this.subject = subject;
        this.templateId = templateId;
        this.segmentId = segmentId;
    }

    public static CampaignForm of(Campaign campaign) {
        return new CampaignForm(campaign.getId(), campaign.getName(), campaign.getSubject(),
                campaign.getTemplate().getTemplateId(), campaign.getSegment().getId());
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public Integer getTemplateId() { return templateId; }
    public void setTemplateId(Integer templateId) { this.templateId = templateId; }
    public Integer getSegmentId() { return segmentId; }
    public void setSegmentId(Integer segmentId) { this.segmentId = segmentId; }
}
