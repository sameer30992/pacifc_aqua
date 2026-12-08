package com.pacificaqua.user;

import com.pacificaqua.common.MediaLimits;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class EmployeeDtos {
  private EmployeeDtos() {}

  public record EmployeeResponse(
      Long id,
      String name,
      String phone,
      String email,
      UserRole role,
      UserStatus status,
      String avatarPath,
      boolean appAccess) {}

  public record EmployeeRequest(
      @NotBlank @Size(max = 120) String name,
      @NotBlank @Size(max = 20) String phone,
      @Size(max = 160) String email,
      @NotNull UserRole role,
      @Size(max = 72) String password,
      /** data URL, existing path, or null — persisted to disk before DB store */
      @Size(max = MediaLimits.MAX_DATA_URL_CHARS, message = MediaLimits.SIZE_MESSAGE)
          String avatarPath) {}

  /** Admin sets a new password — no current password required. */
  public record ResetPasswordRequest(
      @NotBlank @Size(min = 8, max = 72) String password) {}
}
