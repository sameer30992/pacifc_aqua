package com.pacificaqua.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.support.TestFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class UserPrincipalTest {

  @Test
  void mapsUserFieldsAndAuthorities() {
    var user = TestFixtures.user(7L, UserRole.ADMIN);
    user.setName("Sam");
    user.setPhone("9000000000");
    user.setPasswordHash("hash");
    user.setStatus(UserStatus.ACTIVE);

    UserPrincipal p = new UserPrincipal(user);
    assertEquals(7L, p.getId());
    assertEquals("Sam", p.getName());
    assertEquals(UserRole.ADMIN, p.getRole());
    assertEquals("hash", p.getPassword());
    assertEquals("9000000000", p.getUsername());
    assertTrue(p.isEnabled());
    assertTrue(p.isAccountNonLocked());
    assertEquals(
        1,
        p.getAuthorities().stream()
            .filter(a -> a.equals(new SimpleGrantedAuthority("ROLE_ADMIN")))
            .count());
  }

  @Test
  void inactiveUserLockedAndDisabled() {
    var user = TestFixtures.user(1L, UserRole.HELPER);
    user.setStatus(UserStatus.INACTIVE);
    UserPrincipal p = new UserPrincipal(user);
    assertFalse(p.isEnabled());
    assertFalse(p.isAccountNonLocked());
  }
}