package com.pacificaqua.device;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.device.DeviceDtos.RegisterPushTokenRequest;
import com.pacificaqua.domain.DevicePushToken;
import com.pacificaqua.repo.DevicePushTokenRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DevicePushService {
  private final DevicePushTokenRepository tokens;

  public DevicePushService(DevicePushTokenRepository tokens) {
    this.tokens = tokens;
  }

  @Transactional
  public void register(Long userId, RegisterPushTokenRequest req) {
    String token = req.token().trim();
    if (token.length() < 20 || token.length() > 4096) {
      throw ApiException.badRequest("Invalid push token");
    }
    String platform = req.platform() == null || req.platform().isBlank()
        ? "android"
        : req.platform().trim().toLowerCase();

    DevicePushToken row = tokens.findByToken(token).orElse(null);
    if (row != null && row.getUserId() != null && !row.getUserId().equals(userId)) {
      // Prevent takeover of another user's device token.
      throw ApiException.conflict("Push token is already registered to another account");
    }
    if (row == null) {
      row = new DevicePushToken();
      row.setToken(token);
    }
    row.setUserId(userId);
    row.setPlatform(platform);
    tokens.save(row);
  }

  @Transactional
  public void unregister(Long userId, String token) {
    if (token == null || token.isBlank()) return;
    tokens.deleteByUserIdAndToken(userId, token.trim());
  }

  @Transactional(readOnly = true)
  public List<DevicePushToken> tokensForUser(Long userId) {
    return tokens.findByUserId(userId);
  }

  @Transactional
  public void removeToken(String token) {
    if (token == null || token.isBlank()) return;
    tokens.deleteByToken(token.trim());
  }
}
