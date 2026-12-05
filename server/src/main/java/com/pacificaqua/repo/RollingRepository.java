package com.pacificaqua.repo;

import com.pacificaqua.domain.Rolling;
import com.pacificaqua.domain.enums.RollingType;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RollingRepository extends JpaRepository<Rolling, Long> {

  List<Rolling> findByActiveTrueOrderByNameAsc();

  List<Rolling> findByTypeAndActiveTrue(RollingType type);

  boolean existsByActiveTrueAndNameIgnoreCase(String name);

  boolean existsByActiveTrueAndNameIgnoreCaseAndIdNot(String name, Long id);

  @Query("""
      select r from Rolling r
      where r.active = true
        and r.type = com.pacificaqua.domain.enums.RollingType.NEW_ORDERS
        and r.forDate = :day
      order by r.name
      """)
  List<Rolling> findNewOrdersForDate(@Param("day") LocalDate day);
}
