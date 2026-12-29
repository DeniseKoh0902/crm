package site.easy.to.build.crm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import site.easy.to.build.crm.entity.Segment;

import java.util.List;

/** Module 1 customer segments (UC-1). */
@Repository
public interface SegmentRepository extends JpaRepository<Segment, Integer> {

    Segment findByNameIgnoreCase(String name);

    List<Segment> findAllByOrderByNameAsc();
}
