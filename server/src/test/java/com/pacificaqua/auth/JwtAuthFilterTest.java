package com.pacificaqua.auth;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.support.TestFixtures;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JwtAuthFilterTest {

  @Mock private JwtService jwtService;
  @Mock private CustomUserDetailsService userDetailsService;
  @Mock private AuthCookieService cookies;
  @InjectMocks private JwtAuthFilter filter;

  @BeforeEach
  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void bearerTokenSetsAuthentication() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest();
    req.addHeader(HttpHeaders.AUTHORIZATION, "Bearer tok");
    MockHttpServletResponse res = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    Claims claims = mock(Claims.class);
    when(jwtService.parse("tok")).thenReturn(claims);
    when(jwtService.isAccess(claims)).thenReturn(true);
    when(claims.getSubject()).thenReturn("1");
    when(claims.get("name", String.class)).thenReturn("Admin");
    when(claims.get("phone", String.class)).thenReturn("9999999999");
    when(claims.get("email", String.class)).thenReturn("a@test.local");
    when(claims.get("avatarPath", String.class)).thenReturn(null);
    when(claims.get("role", String.class)).thenReturn("ADMIN");
    when(claims.get("status", String.class)).thenReturn("ACTIVE");

    filter.doFilter(req, res, chain);
    assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    verify(userDetailsService, never()).loadById(anyLong());
    verify(chain).doFilter(req, res);
  }

  @Test
  void bearerFallsBackToDbWhenClaimsIncomplete() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest();
    req.addHeader(HttpHeaders.AUTHORIZATION, "Bearer tok");
    MockHttpServletResponse res = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    Claims claims = mock(Claims.class);
    UserPrincipal principal = TestFixtures.principal(UserRole.ADMIN);
    when(jwtService.parse("tok")).thenReturn(claims);
    when(jwtService.isAccess(claims)).thenReturn(true);
    when(claims.getSubject()).thenReturn("1");
    when(claims.get("role", String.class)).thenReturn(null); // forces fromAccessClaims failure
    when(jwtService.userId(claims)).thenReturn(1L);
    when(userDetailsService.loadById(1L)).thenReturn(principal);

    filter.doFilter(req, res, chain);
    assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    verify(userDetailsService).loadById(1L);
    verify(chain).doFilter(req, res);
  }

  @Test
  void cookieTokenWhenNoBearer() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest();
    MockHttpServletResponse res = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);
    when(cookies.read(req, AuthCookieService.ACCESS_COOKIE)).thenReturn("cookie-tok");

    Claims claims = mock(Claims.class);
    when(jwtService.parse("cookie-tok")).thenReturn(claims);
    when(jwtService.isAccess(claims)).thenReturn(false);

    filter.doFilter(req, res, chain);
    assertNull(SecurityContextHolder.getContext().getAuthentication());
    verify(userDetailsService, never()).loadById(anyLong());
    verify(chain).doFilter(req, res);
  }

  @Test
  void invalidTokenClearsContext() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest();
    req.addHeader(HttpHeaders.AUTHORIZATION, "Bearer bad");
    MockHttpServletResponse res = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);
    when(jwtService.parse("bad")).thenThrow(new RuntimeException("invalid"));

    filter.doFilter(req, res, chain);
    assertNull(SecurityContextHolder.getContext().getAuthentication());
    verify(chain).doFilter(req, res);
  }
}