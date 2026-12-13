package com.pacificaqua.repo;

import com.pacificaqua.domain.RollingCrew;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RollingCrewRepository extends JpaRepository<RollingCrew, Long> {

  Optional<RollingCrew> findByRollingIdAndEffectiveDateIsNull(Long rollingId);

  Optional<RollingCrew> findByRollingIdAndEffectiveDate(Long rollingId, LocalDate effectiveDate);

  @Query("""
      select c from RollingCrew c
      where c.rollingId = :rollingId
        and (c.effectiveDate = :day or c.effectiveDate is null)
      order by case when c.effectiveDate is null then 1 else 0 end
      """)
  List<RollingCrew> findCrewCandidates(@Param("rollingId") Long rollingId, @Param("day") LocalDate day);

  @Query("""
      select c from RollingCrew c
      where c.rollingId in :rollingIds
        and (c.effectiveDate = :day or c.effectiveDate is null)
      """)
  List<RollingCrew> findCrewCandidatesForRollings(
      @Param("rollingIds") Collection<Long> rollingIds, @Param("day") LocalDate day);

  @Query("""
      select c from RollingCrew c
      where (c.driverUserId = :userId or c.helperUserId = :userId)
        and (c.effectiveDate = :day or c.effectiveDate is null)
      """)
  List<RollingCrew> findByUserForDay(@Param("userId") Long userId, @Param("day") LocalDate day);
}
