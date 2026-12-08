package com.pacificaqua.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pacificaqua.support.TestFixtures;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

  private JwtService jwtService;

  @BeforeEach
  void setUp() {
    jwtService = new JwtService(TestFixtures.appProperties());
  }

  @Test
  void createAccessAndRefreshTokens() {
    var user = TestFixtures.user(42L, com.pacificaqua.domain.enums.UserRole.ADMIN);
    user.setName("Alex");

    String access = jwtService.createAccessToken(user);
    String refresh = jwtService.createRefreshToken(user);

    Claims accessClaims = jwtService.parse(access);
    assertEquals("42", accessClaims.getSubject());
    assertEquals("Alex", accessClaims.get("name", String.class));
    assertEquals("ADMIN", accessClaims.get("role", String.class));
    assertTrue(jwtService.isAccess(accessClaims));
    assertFalse(jwtService.isRefresh(accessClaims));
    assertEquals(42L, jwtService.userId(accessClaims));

    Claims refreshClaims = jwtService.parse(refresh);
    assertTrue(jwtService.isRefresh(refreshClaims));
    assertFalse(jwtService.isAccess(refreshClaims));
  }
}