package com.pacificaqua.repo;

import com.pacificaqua.domain.AppRelease;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppReleaseRepository extends JpaRepository<AppRelease, Long> {
  Optional<AppRelease> findFirstByPlatformAndActiveTrueOrderByVersionCodeDesc(String platform);

  List<AppRelease> findByPlatformAndActiveTrue(String platform);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("update AppRelease r set r.active = false where r.platform = :platform and r.active = true")
  int deactivatePlatform(@Param("platform") String platform);
}
