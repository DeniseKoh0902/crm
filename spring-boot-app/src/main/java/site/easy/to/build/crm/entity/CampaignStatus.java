package site.easy.to.build.crm.entity;

/** Life of a campaign: DRAFT (UC-21), SCHEDULED (UC-23), then SENDING and SENT or FAILED (UC-24). */
public enum CampaignStatus {
    DRAFT, SCHEDULED, SENDING, SENT, FAILED
}
