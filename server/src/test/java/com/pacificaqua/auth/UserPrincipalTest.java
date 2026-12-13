package com.pacificaqua.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.support.TestFixtures;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

class UserPrincipalTest {

  @Test
  void fromAccessClaimsBuildsPrincipal() {
    Claims claims = mock(Claims.class);
    when(claims.getSubject()).thenReturn("42");
    when(claims.get("name", String.class)).thenReturn("Helper");
    when(claims.get("phone", String.class)).thenReturn("9000000001");
    when(claims.get("email", String.class)).thenReturn("h@test.local");
    when(claims.get("avatarPath", String.class)).thenReturn("/a.jpg");
    when(claims.get("role", String.class)).thenReturn("HELPER");
    when(claims.get("status", String.class)).thenReturn("ACTIVE");

    UserPrincipal p = UserPrincipal.fromAccessClaims(claims);
    assertEquals(42L, p.getId());
    assertEquals("Helper", p.getName());
    assertEquals("9000000001", p.getPhone());
    assertEquals("h@test.local", p.getEmail());
    assertEquals("/a.jpg", p.getAvatarPath());
    assertEquals(UserRole.HELPER, p.getRole());
    assertEquals(UserStatus.ACTIVE, p.getStatus());
    assertTrue(p.isEnabled());
    assertEquals(
        AuthService.toDto(p).email(),
        "h@test.local");
  }

  @Test
  void fromAccessClaimsDefaultsStatusWhenMissing() {
    Claims claims = mock(Claims.class);
    when(claims.getSubject()).thenReturn("7");
    when(claims.get("name", String.class)).thenReturn("Admin");
    when(claims.get("phone", String.class)).thenReturn("9999999999");
    when(claims.get("email", String.class)).thenReturn(null);
    when(claims.get("avatarPath", String.class)).thenReturn(null);
    when(claims.get("role", String.class)).thenReturn("ADMIN");
    when(claims.get("status", String.class)).thenReturn(null);

    UserPrincipal p = UserPrincipal.fromAccessClaims(claims);
    assertEquals(UserStatus.ACTIVE, p.getStatus());
    assertEquals(UserRole.ADMIN, p.getRole());
  }

  @Test
  void fromUserCopiesFields() {
    var user = TestFixtures.user(3L, UserRole.ACCOUNTANT);
    user.setEmail("acc@test.local");
    user.setAvatarPath("/x.png");
    UserPrincipal p = new UserPrincipal(user);
    assertEquals(3L, p.getId());
    assertEquals("acc@test.local", p.getEmail());
    assertEquals("/x.png", p.getAvatarPath());
    assertEquals(UserRole.ACCOUNTANT, p.getRole());
  }
}
