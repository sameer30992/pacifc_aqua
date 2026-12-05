package com.pacificaqua.auth;

import com.pacificaqua.auth.AuthDtos.AuthResponse;
import com.pacificaqua.auth.AuthDtos.LoginRequest;
import com.pacificaqua.auth.AuthDtos.ProfileUpdateRequest;
import com.pacificaqua.auth.AuthDtos.SignupRequest;
import com.pacificaqua.auth.AuthDtos.UserDto;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.common.AvatarStorageService;
import com.pacificaqua.common.TextSanitizer;
import com.pacificaqua.domain.User;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.security.LoginLockoutService;
import io.jsonwebtoken.Claims;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
  private final UserRepository users;
  private final PasswordEncoder encoder;
  private final JwtService jwtService;
  private final LoginLockoutService lockout;
  private final AvatarStorageService avatars;

  public AuthService(
      UserRepository users,
      PasswordEncoder encoder,
      JwtService jwtService,
      LoginLockoutService lockout,
      AvatarStorageService avatars) {
    this.users = users;
    this.encoder = encoder;
    this.jwtService = jwtService;
    this.lockout = lockout;
    this.avatars = avatars;
  }

  @Transactional(readOnly = true)
  public AuthResponse login(LoginRequest req, String clientIp) {
    String identity = req.phoneOrEmail().trim().toLowerCase();
    String lockKey = identity + "|" + (clientIp == null ? "unknown" : clientIp);
    lockout.assertNotLocked(lockKey);

    User user = users.findByPhone(req.phoneOrEmail().trim())
        .or(() -> users.findByEmailIgnoreCase(req.phoneOrEmail().trim()))
        .orElse(null);
    if (user == null
        || user.getStatus() != UserStatus.ACTIVE
        || !encoder.matches(req.password(), user.getPasswordHash())) {
      lockout.onFailure(lockKey);
      throw ApiException.unauthorized("Invalid phone/email or password");
    }
    String mode = req.appMode() == null ? "" : req.appMode().trim().toUpperCase();
    if (mode.isBlank()) mode = "ADMIN";
    if ("FIELD".equals(mode)) {
      if (!user.getRole().canUseFieldApp()) {
        throw ApiException.forbidden("This account cannot use the Field app");
      }
    } else if ("ADMIN".equals(mode)) {
      if (!user.getRole().canUseAdminWeb()) {
        throw ApiException.forbidden("No access to Admin Control — use the Field app");
      }
    } else {
      throw ApiException.badRequest("Invalid app mode");
    }
    lockout.onSuccess(lockKey);
    return tokensFor(user);
  }

  /** Change own name, phone, password, and/or avatar. */
  @Transactional
  public UserDto updateProfile(Long userId, ProfileUpdateRequest req) {
    User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User not found"));
    boolean nameChange = false;
    String nextName = null;
    if (req.name() != null && !req.name().isBlank()) {
      nextName = TextSanitizer.cleanRequired(req.name(), "Name");
      if (nextName.length() > 120) throw ApiException.badRequest("Name too long");
      nameChange = !nextName.equals(user.getName());
    }
    boolean phoneChange = req.phone() != null && !req.phone().isBlank()
        && !req.phone().trim().equals(user.getPhone());
    boolean passChange = req.newPassword() != null && !req.newPassword().isBlank();
    boolean avatarTouched = req.avatarPath() != null; // "" clears; data URL / path updates

    if (!nameChange && !phoneChange && !passChange && !avatarTouched) {
      throw ApiException.badRequest("Nothing to update");
    }
    if (phoneChange || passChange) {
      if (req.currentPassword() == null || req.currentPassword().isBlank()) {
        throw ApiException.badRequest("Current password is required");
      }
      if (!encoder.matches(req.currentPassword(), user.getPasswordHash())) {
        throw ApiException.unauthorized("Current password is incorrect");
      }
    }
    if (nameChange) {
      user.setName(nextName);
    }
    if (phoneChange) {
      String phone = normalizePhone(req.phone());
      users.findByPhone(phone).ifPresent(other -> {
        if (!other.getId().equals(userId)) throw ApiException.conflict("Phone already registered");
      });
      user.setPhone(phone);
    }
    if (passChange) {
      if (req.currentPassword() != null && req.newPassword().equals(req.currentPassword())) {
        throw ApiException.badRequest("New password must be different");
      }
      user.setPasswordHash(encoder.encode(req.newPassword()));
    }
    if (avatarTouched) {
      user.setAvatarPath(avatars.persist(req.avatarPath().isBlank() ? null : req.avatarPath()));
    }
    return toDto(users.save(user));
  }

  /** Public signup → ACCOUNTANT (office). Helpers are created by staff. */
  @Transactional
  public AuthResponse signup(SignupRequest req) {
    String phone = normalizePhone(req.phone());
    if (users.existsByPhone(phone)) {
      throw ApiException.conflict("Phone already registered");
    }
    String name = TextSanitizer.cleanRequired(req.name(), "Name");
    if (name.length() > 120) throw ApiException.badRequest("Name too long");
    User user = new User();
    user.setName(name);
    user.setPhone(phone);
    user.setPasswordHash(encoder.encode(req.password()));
    user.setRole(UserRole.ACCOUNTANT);
    user.setStatus(UserStatus.ACTIVE);
    users.save(user);
    return tokensFor(user);
  }

  private static String normalizePhone(String raw) {
    String digits = raw == null ? "" : raw.replaceAll("\\D", "");
    if (digits.length() < 10) {
      throw ApiException.badRequest("Enter a valid mobile number");
    }
    if (digits.length() > 10) {
      digits = digits.substring(digits.length() - 10);
    }
    return digits;
  }

  @Transactional(readOnly = true)
  public AuthResponse refresh(String refreshToken) {
    try {
      Claims claims = jwtService.parse(refreshToken);
      if (!jwtService.isRefresh(claims)) {
        throw ApiException.unauthorized("Invalid refresh token");
      }
      User user = users.findById(jwtService.userId(claims))
          .orElseThrow(() -> ApiException.unauthorized("User not found"));
      if (user.getStatus() != UserStatus.ACTIVE) {
        throw ApiException.forbidden("User is inactive");
      }
      return tokensFor(user);
    } catch (ApiException ex) {
      throw ex;
    } catch (Exception ex) {
      throw ApiException.unauthorized("Invalid refresh token");
    }
  }

  public static UserDto toDto(User user) {
    return new UserDto(
        user.getId(),
        user.getName(),
        user.getPhone(),
        user.getEmail(),
        user.getRole(),
        user.getAvatarPath());
  }

  private AuthResponse tokensFor(User user) {
    return new AuthResponse(jwtService.createAccessToken(user), jwtService.createRefreshToken(user), toDto(user));
  }
}
