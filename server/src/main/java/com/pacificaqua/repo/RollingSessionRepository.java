package com.pacificaqua.repo;

import com.pacificaqua.domain.RollingSession;
import com.pacificaqua.domain.enums.RollingSessionStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RollingSessionRepository extends JpaRepository<RollingSession, Long> {

  Optional<RollingSession> findByRollingIdAndSessionDate(Long rollingId, LocalDate sessionDate);

  List<RollingSession> findByRollingIdInAndSessionDate(Collection<Long> rollingIds, LocalDate sessionDate);

  Optional<RollingSession> findFirstByRollingIdAndStatusOrderByStartedAtDesc(
      Long rollingId, RollingSessionStatus status);

  List<RollingSession> findBySessionDateAndStatus(LocalDate sessionDate, RollingSessionStatus status);
}
