package com.pacificaqua.user;

import com.pacificaqua.auth.RbacService;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.common.AvatarStorageService;
import com.pacificaqua.common.PageResponse;
import com.pacificaqua.common.TextSanitizer;
import com.pacificaqua.domain.User;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.user.EmployeeDtos.EmployeeRequest;
import com.pacificaqua.user.EmployeeDtos.EmployeeResponse;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmployeeService {
  private static final long HELPERS_CACHE_TTL_MS = 30_000L;

  private final UserRepository users;
  private final PasswordEncoder encoder;
  private final AvatarStorageService avatars;
  private final RbacService rbac;

  private final Object helpersCacheLock = new Object();
  private volatile List<EmployeeResponse> cachedHelpers;
  private volatile long cachedHelpersAtMs;

  public EmployeeService(
      UserRepository users,
      PasswordEncoder encoder,
      AvatarStorageService avatars,
      RbacService rbac) {
    this.users = users;
    this.encoder = encoder;
    this.avatars = avatars;
    this.rbac = rbac;
  }

  @Transactional(readOnly = true)
  public List<EmployeeResponse> list(String q, UserRole role, UserStatus status) {
    rbac.requireCanManageStaff();
    return users.search(blankToNull(q), role, status).stream().map(this::toDto).toList();
  }

  @Transactional(readOnly = true)
  public PageResponse<EmployeeResponse> listPage(
      String q, UserRole role, UserStatus status, int page, int size) {
    rbac.requireCanManageStaff();
    int pageNo = Math.max(page, 0);
    int pageSize = Math.min(Math.max(size, 1), 100);
    Page<User> result =
        users.searchPage(
            blankToNull(q),
            role,
            status,
            PageRequest.of(pageNo, pageSize, Sort.by(Sort.Direction.ASC, "name")));
    return PageResponse.from(result.map(this::toDto));
  }

  /** Active helpers for order/visit assignment (desk + future mobile). */
  @Transactional(readOnly = true)
  public List<EmployeeResponse> listActiveHelpers() {
    long now = System.currentTimeMillis();
    List<EmployeeResponse> hit = cachedHelpers;
    if (hit != null && now - cachedHelpersAtMs < HELPERS_CACHE_TTL_MS) {
      return hit;
    }
    synchronized (helpersCacheLock) {
      now = System.currentTimeMillis();
      hit = cachedHelpers;
      if (hit != null && now - cachedHelpersAtMs < HELPERS_CACHE_TTL_MS) {
        return hit;
      }
      List<EmployeeResponse> built =
          users.search(null, UserRole.HELPER, UserStatus.ACTIVE).stream().map(this::toDto).toList();
      cachedHelpers = built;
      cachedHelpersAtMs = now;
      return built;
    }
  }

  private void bustHelpersCache() {
    cachedHelpers = null;
    cachedHelpersAtMs = 0L;
  }

  @Transactional
  public EmployeeResponse create(EmployeeRequest req) {
    rbac.requireCanManageStaff();
    rbac.requireCanAssign(req.role());
    if (users.existsByPhone(req.phone().trim())) {
      throw ApiException.conflict("Phone already registered");
    }
    if (req.email() != null && !req.email().isBlank() && users.existsByEmailIgnoreCase(req.email().trim())) {
      throw ApiException.conflict("Email already registered");
    }
    String raw = req.password() == null ? "" : req.password().trim();
    if (raw.length() < 8) {
      throw ApiException.badRequest("Password must be at least 8 characters");
    }
    User user = new User();
    apply(user, req);
    user.setPasswordHash(encoder.encode(raw));
    user.setStatus(UserStatus.ACTIVE);
    EmployeeResponse dto = toDto(users.save(user));
    bustHelpersCache();
    return dto;
  }

  @Transactional
  public EmployeeResponse update(Long id, EmployeeRequest req) {
    rbac.requireCanEditStaff();
    User user = users.findById(id).orElseThrow(() -> ApiException.notFound("Employee not found"));
    rbac.requireCanManageUser(id, user.getRole());
    rbac.requireCanAssign(req.role());
    // Cannot promote/demote into a role you cannot assign; also cannot change a protected user
    if (user.getRole() != req.role()) {
      rbac.requireCanManage(user.getRole());
      rbac.requireCanAssign(req.role());
    }
    users.findByPhone(req.phone().trim()).ifPresent(other -> {
      if (!other.getId().equals(id)) throw ApiException.conflict("Phone already registered");
    });
    if (req.email() != null && !req.email().isBlank()) {
      users.findByEmailIgnoreCase(req.email().trim()).ifPresent(other -> {
        if (!other.getId().equals(id)) throw ApiException.conflict("Email already registered");
      });
    }
    apply(user, req);
    if (req.password() != null && !req.password().isBlank()) {
      String raw = req.password().trim();
      if (raw.length() < 8) {
        throw ApiException.badRequest("Password must be at least 8 characters");
      }
      user.setPasswordHash(encoder.encode(raw));
    }
    EmployeeResponse dto = toDto(users.save(user));
    bustHelpersCache();
    return dto;
  }

  /** Admin/superadmin sets employee password without knowing the current one. */
  @Transactional
  public EmployeeResponse resetPassword(Long id, String newPassword) {
    rbac.requireCanEditStaff();
    User user = users.findById(id).orElseThrow(() -> ApiException.notFound("Employee not found"));
    rbac.requireCanManageUser(id, user.getRole());
    String raw = newPassword == null ? "" : newPassword.trim();
    if (raw.length() < 8) {
      throw ApiException.badRequest("Password must be at least 8 characters");
    }
    user.setPasswordHash(encoder.encode(raw));
    return toDto(users.save(user));
  }

  @Transactional
  public EmployeeResponse setStatus(Long id, UserStatus status) {
    rbac.requireCanEditStaff();
    User user = users.findById(id).orElseThrow(() -> ApiException.notFound("Employee not found"));
    rbac.requireCanManageUser(id, user.getRole());
    if (user.getRole() == UserRole.SUPERADMIN && status == UserStatus.INACTIVE) {
      // Only another superadmin path already allowed via canManage; still block self-deactivate if desired
      if (rbac.actor().getId().equals(id)) {
        throw ApiException.forbidden("Cannot deactivate your own superadmin account");
      }
    }
    user.setStatus(status);
    EmployeeResponse dto = toDto(users.save(user));
    bustHelpersCache();
    return dto;
  }

  private void apply(User user, EmployeeRequest req) {
    user.setName(TextSanitizer.cleanRequired(req.name(), "Name"));
    user.setPhone(req.phone().trim());
    String email = req.email() == null || req.email().isBlank() ? null : req.email().trim();
    if (email != null) {
      email = TextSanitizer.clean(email);
      if (email != null && !email.contains("@")) {
        throw ApiException.badRequest("Invalid email");
      }
    }
    user.setEmail(email);
    user.setRole(req.role());
    String previous = user.getAvatarPath();
    user.setAvatarPath(avatars.persist(req.avatarPath(), previous));
  }

  private EmployeeResponse toDto(User u) {
    boolean access = u.getStatus() == UserStatus.ACTIVE;
    return new EmployeeResponse(
        u.getId(), u.getName(), u.getPhone(), u.getEmail(), u.getRole(), u.getStatus(), u.getAvatarPath(), access);
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.trim();
  }
}
