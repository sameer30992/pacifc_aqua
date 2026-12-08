package com.pacificaqua.device;

import com.pacificaqua.auth.SecurityUtils;
import com.pacificaqua.auth.UserPrincipal;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.device.DeviceDtos.RegisterPushTokenRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/devices")
public class DeviceController {
  private final DevicePushService devices;

  public DeviceController(DevicePushService devices) {
    this.devices = devices;
  }

  @PostMapping("/push-token")
  @PreAuthorize("hasAnyRole('HELPER','ADMIN','SUPERADMIN')")
  public Map<String, Object> register(@Valid @RequestBody RegisterPushTokenRequest body) {
    UserPrincipal user = SecurityUtils.requireUser();
    if (!user.getRole().canUseFieldApp()) {
      throw ApiException.forbidden("Push tokens are only for Field app accounts");
    }
    devices.register(user.getId(), body);
    return Map.of("ok", true);
  }

  @DeleteMapping("/push-token")
  @PreAuthorize("hasAnyRole('HELPER','ADMIN','SUPERADMIN')")
  public Map<String, Object> unregister(@Valid @RequestBody RegisterPushTokenRequest body) {
    Long userId = SecurityUtils.requireUser().getId();
    devices.unregister(userId, body.token());
    return Map.of("ok", true);
  }
}
