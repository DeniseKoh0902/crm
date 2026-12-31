package site.easy.to.build.crm.service.campaign;

import site.easy.to.build.crm.entity.Customer;

/** The filled email for one recipient. */
public record CampaignPreview(Customer recipient, String html) {
}
