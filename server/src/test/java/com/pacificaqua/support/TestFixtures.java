package com.pacificaqua.support;

import com.pacificaqua.auth.UserPrincipal;
import com.pacificaqua.config.AppProperties;
import com.pacificaqua.domain.User;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

public final class TestFixtures {
  public static final String JWT_SECRET = "pacific-aqua-test-secret-key-32b-minimum!!";

  private TestFixtures() {}

  public static AppProperties appProperties() {
    AppProperties props = new AppProperties();
    props.getJwt().setSecret(JWT_SECRET);
    props.getJwt().setAccessTokenMinutes(60);
    props.getJwt().setRefreshTokenDays(14);
    props.getCors().setAllowedOrigins("http://localhost:5173,https://*.trycloudflare.com");
    props.getCookie().setSecure(false);
    props.getCookie().setSameSite("Lax");
    props.getUpload().setDir("./data/uploads-test");
    props.getFcm().setEnabled(false);
    return props;
  }

  public static User user(Long id, UserRole role) {
    User u = new User();
    u.setId(id);
    u.setName("Test " + role.name());
    u.setPhone("900000000" + (id % 10));
    u.setEmail("user" + id + "@test.local");
    u.setPasswordHash("$2a$12$hashed");
    u.setRole(role);
    u.setStatus(UserStatus.ACTIVE);
    u.setAvatarPath("/uploads/avatar.png");
    return u;
  }

  public static UserPrincipal principal(User user) {
    return new UserPrincipal(user);
  }

  public static UserPrincipal principal(UserRole role) {
    return new UserPrincipal(user(1L, role));
  }

  public static UserPrincipal principal(Long id, UserRole role) {
    return new UserPrincipal(user(id, role));
  }

  public static void setSecurityContext(UserPrincipal principal) {
    var auth =
        new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    SecurityContextHolder.getContext().setAuthentication(auth);
  }

  public static void authenticate(UserRole role) {
    setSecurityContext(principal(role));
  }

  public static void authenticate(User user) {
    setSecurityContext(principal(user));
  }

  public static void clearAuth() {
    SecurityContextHolder.clearContext();
  }

  /** Many JPA entities expose getId but not setId — tests use reflection. */
  public static void setEntityId(Object entity, Long id) {
    try {
      var field = entity.getClass().getDeclaredField("id");
      field.setAccessible(true);
      field.set(entity, id);
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException("Cannot set id on " + entity.getClass().getName(), e);
    }
  }
}
