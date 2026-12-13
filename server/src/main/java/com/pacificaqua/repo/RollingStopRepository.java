package com.pacificaqua.repo;

import com.pacificaqua.domain.RollingStop;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RollingStopRepository extends JpaRepository<RollingStop, Long> {

  List<RollingStop> findByRollingIdOrderBySortOrderAscIdAsc(Long rollingId);

  List<RollingStop> findByRollingIdInOrderByRollingIdAscSortOrderAscIdAsc(Collection<Long> rollingIds);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("delete from RollingStop s where s.rollingId = :rollingId")
  void deleteByRollingId(@Param("rollingId") Long rollingId);

  Optional<RollingStop> findByRollingIdAndCustomerId(Long rollingId, Long customerId);

  @Query("""
      select s from RollingStop s
      join Rolling r on r.id = s.rollingId
      where r.active = true
        and s.customerId = :customerId
      """)
  List<RollingStop> findActiveStopsForCustomer(@Param("customerId") Long customerId);

  @Query("""
      select distinct s.customerId from RollingStop s
      join Rolling r on r.id = s.rollingId
      where r.active = true
        and r.type = com.pacificaqua.domain.enums.RollingType.STANDARD_DAILY
      """)
  List<Long> findCustomerIdsOnActiveStandardDaily();

  @Query("""
      select s from RollingStop s
      join Rolling r on r.id = s.rollingId
      where r.active = true
        and r.type = com.pacificaqua.domain.enums.RollingType.STANDARD_DAILY
        and s.customerId = :customerId
      order by s.sortOrder
      """)
  List<RollingStop> findStandardDailyStopsForCustomer(@Param("customerId") Long customerId);
}
