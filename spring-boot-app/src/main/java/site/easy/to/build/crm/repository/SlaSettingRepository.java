package site.easy.to.build.crm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.SlaSetting;

/** Module 3 SLA hours per priority. */
@Repository
public interface SlaSettingRepository extends JpaRepository<SlaSetting, String> {
}
