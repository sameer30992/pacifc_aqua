package com.pacificaqua.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SecurityHeadersFilterTest {

  private final SecurityHeadersFilter filter = new SecurityHeadersFilter();

  @Test
  void apiHeaders() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/x");
    MockHttpServletResponse res = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    filter.doFilter(req, res, chain);

    assertEquals("nosniff", res.getHeader("X-Content-Type-Options"));
    assertEquals("DENY", res.getHeader("X-Frame-Options"));
    assertEquals("same-origin", res.getHeader("Cross-Origin-Opener-Policy"));
    assertEquals(true, res.getHeader("Content-Security-Policy").contains("frame-ancestors"));
    verify(chain).doFilter(req, res);
  }

  @Test
  void uploadHeaders() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest("GET", "/uploads/avatar.png");
    MockHttpServletResponse res = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    filter.doFilter(req, res, chain);

    assertEquals("cross-origin", res.getHeader("Cross-Origin-Resource-Policy"));
    assertEquals("*", res.getHeader("Access-Control-Allow-Origin"));
    assertEquals("public, max-age=86400", res.getHeader("Cache-Control"));
    verify(chain).doFilter(req, res);
  }
}