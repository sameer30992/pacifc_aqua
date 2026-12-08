package com.pacificaqua.device;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class DeviceDtos {
  private DeviceDtos() {}

  public record RegisterPushTokenRequest(
      @NotBlank @Size(max = 512) String token,
      @Size(max = 20) String platform) {}
}
