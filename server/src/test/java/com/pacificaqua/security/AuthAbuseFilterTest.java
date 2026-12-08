package com.pacificaqua.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class AuthAbuseFilterTest {

  private AuthRateLimiter limiter;
  private AuthAbuseFilter filter;
  private final ObjectMapper mapper = new ObjectMapper();

  @BeforeEach
  void setUp() {
    limiter = new AuthRateLimiter();
    filter = new AuthAbuseFilter(limiter, mapper);
  }

  @Test
  void shouldNotFilterNonAuthPaths() {
    assertTrue(filter.shouldNotFilter(new MockHttpServletRequest("POST", "/orders")));
    assertTrue(filter.shouldNotFilter(new MockHttpServletRequest("POST", "/")));
  }

  @Test
  void loginPathRateLimited() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/login");
    req.setRemoteAddr("10.0.0.1");
    MockHttpServletResponse res = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    filter.doFilter(req, res, chain);
    verify(chain).doFilter(req, res);
  }

  @Test
  void refreshAndSignupPathsFiltered() throws Exception {
    FilterChain chain = mock(FilterChain.class);
    MockHttpServletResponse refreshRes = new MockHttpServletResponse();
    MockHttpServletResponse signupRes = new MockHttpServletResponse();

    MockHttpServletRequest refresh = new MockHttpServletRequest("POST", "/auth/refresh");
    refresh.setRemoteAddr("10.0.0.2");
    filter.doFilter(refresh, refreshRes, chain);

    MockHttpServletRequest signup = new MockHttpServletRequest("POST", "/auth/signup");
    signup.setRemoteAddr("10.0.0.3");
    filter.doFilter(signup, signupRes, chain);

    verify(chain).doFilter(refresh, refreshRes);
    verify(chain).doFilter(signup, signupRes);
  }

  @Test
  void rateLimitWritesJsonError() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/login");
    req.setRemoteAddr("10.0.0.9");
    FilterChain chain = mock(FilterChain.class);

    for (int i = 0; i < 30; i++) {
      filter.doFilter(req, new MockHttpServletResponse(), chain);
    }
    MockHttpServletResponse limited = new MockHttpServletResponse();
    filter.doFilter(req, limited, chain);
    assertEquals(429, limited.getStatus());
    assertTrue(limited.getContentAsString().contains("RATE_LIMITED"));
  }
}