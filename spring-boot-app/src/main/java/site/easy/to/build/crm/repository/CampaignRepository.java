package site.easy.to.build.crm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.Campaign;

import java.util.List;

/** Module 5 campaigns (UC-21). */
@Repository
public interface CampaignRepository extends JpaRepository<Campaign, Integer> {

    Campaign findByNameIgnoreCase(String name);

    List<Campaign> findAllByOrderByCreatedAtDesc();

    List<Campaign> findByCreatedBy_IdOrderByCreatedAtDesc(int userId);

    boolean existsByTemplate_TemplateId(int templateId);
}
