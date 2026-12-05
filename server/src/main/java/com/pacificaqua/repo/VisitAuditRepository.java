package com.pacificaqua.repo;

import com.pacificaqua.domain.VisitAudit;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VisitAuditRepository extends JpaRepository<VisitAudit, Long> {
  List<VisitAudit> findByVisitIdOrderByCreatedAtDesc(Long visitId);
}
