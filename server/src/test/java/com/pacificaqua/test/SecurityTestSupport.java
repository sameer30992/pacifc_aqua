package com.pacificaqua.test;

import com.pacificaqua.auth.UserPrincipal;
import com.pacificaqua.domain.User;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityTestSupport {
  private SecurityTestSupport() {}

  public static UserPrincipal principal(Long id, UserRole role) {
    User u = new User();
    u.setId(id);
    u.setName(role.name() + "-" + id);
    u.setPhone("900000" + String.format("%04d", id % 10000));
    u.setPasswordHash("hash");
    u.setRole(role);
    u.setStatus(UserStatus.ACTIVE);
    return new UserPrincipal(u);
  }

  public static UserPrincipal admin() {
    return principal(1L, UserRole.ADMIN);
  }

  public static UserPrincipal helper(Long id) {
    return principal(id, UserRole.HELPER);
  }

  public static void authenticate(UserPrincipal principal) {
    var auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    SecurityContextHolder.getContext().setAuthentication(auth);
  }

  public static void clear() {
    SecurityContextHolder.clearContext();
  }
}