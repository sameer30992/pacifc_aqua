package com.pacificaqua.repo;

import com.pacificaqua.domain.DevicePushToken;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DevicePushTokenRepository extends JpaRepository<DevicePushToken, Long> {
  Optional<DevicePushToken> findByToken(String token);

  List<DevicePushToken> findByUserId(Long userId);

  void deleteByToken(String token);

  void deleteByUserIdAndToken(Long userId, String token);
}
