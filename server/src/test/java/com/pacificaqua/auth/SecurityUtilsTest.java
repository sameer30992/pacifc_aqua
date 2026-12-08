package com.pacificaqua.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.support.TestFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class SecurityUtilsTest {

  @AfterEach
  void tearDown() {
    TestFixtures.clearAuth();
  }

  @Test
  void requireUserWhenMissing() {
    TestFixtures.clearAuth();
    assertThrows(ApiException.class, SecurityUtils::requireUser);
  }

  @Test
  void requireUserWhenWrongPrincipal() {
    SecurityContextHolder.getContext()
        .setAuthentication(new UsernamePasswordAuthenticationToken("anon", null));
    assertThrows(ApiException.class, SecurityUtils::requireUser);
  }

  @Test
  void requireUserReturnsPrincipal() {
    TestFixtures.authenticate(UserRole.ADMIN);
    assertEquals(UserRole.ADMIN, SecurityUtils.requireUser().getRole());
  }
}
