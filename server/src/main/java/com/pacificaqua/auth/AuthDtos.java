package com.pacificaqua.auth;

import com.pacificaqua.common.MediaLimits;
import com.pacificaqua.domain.enums.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {
  private AuthDtos() {}

  /**
   * @param appMode {@code FIELD} (mobile) or {@code ADMIN} (Admin Control); default ADMIN when blank
   */
  public record LoginRequest(
      @NotBlank String phoneOrEmail,
      @NotBlank String password,
      String appMode) {}

  public record SignupRequest(
      @NotBlank @Size(min = 2, max = 120) String name,
      @NotBlank @Size(min = 10, max = 20) String phone,
      @NotBlank @Size(min = 6, max = 72) String password) {}

  /**
   * Update own name, phone, password, and/or avatar.
   * currentPassword required when changing phone or password.
   */
  public record ProfileUpdateRequest(
      @Size(min = 2, max = 120) String name,
      @Size(min = 6, max = 72) String currentPassword,
      @Size(min = 10, max = 20) String phone,
      @Size(min = 6, max = 72) String newPassword,
      /** data URL, existing path, empty string to clear, or null to leave unchanged */
      @Size(max = MediaLimits.MAX_DATA_URL_CHARS, message = MediaLimits.SIZE_MESSAGE)
          String avatarPath) {}

  public record RefreshRequest(@NotBlank String refreshToken) {}

  public record UserDto(
      Long id, String name, String phone, String email, UserRole role, String avatarPath) {}

  public record AuthResponse(String accessToken, String refreshToken, UserDto user) {}

  /** Browser session payload — tokens stay in HttpOnly cookies only. */
  public record SessionResponse(UserDto user) {}
}

