package com.pacificaqua.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacificaqua.support.TestFixtures;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class MutatingRequestGuardFilterTest {

  private MutatingRequestGuardFilter filter;

  @BeforeEach
  void setUp() {
    filter = new MutatingRequestGuardFilter(TestFixtures.appProperties(), new ObjectMapper());
  }

  @Test
  void shouldNotFilterGet() {
    MockHttpServletRequest req = new MockHttpServletRequest("GET", "/orders");
    assertTrue(filter.shouldNotFilter(req));
  }

  @Test
  void shouldNotFilterWsPaths() {
    assertTrue(filter.shouldNotFilter(new MockHttpServletRequest("POST", "/ws/connect")));
    assertTrue(filter.shouldNotFilter(new MockHttpServletRequest("POST", "/error")));
  }

  @Test
  void rejectsMissingXRequestedWith() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest("POST", "/auth/login");
    req.addHeader("Origin", "http://localhost:5173");
    MockHttpServletResponse res = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    filter.doFilter(req, res, chain);

    assertEquals(403, res.getStatus());
    assertTrue(res.getContentAsString().contains("Missing client header"));
  }

  @Test
  void allowsValidOrigin() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest("POST", "/orders");
    req.addHeader("X-Requested-With", "XMLHttpRequest");
    req.addHeader("Origin", "http://localhost:5173");
    MockHttpServletResponse res = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    filter.doFilter(req, res, chain);
    verify(chain).doFilter(req, res);
  }

  @Test
  void rejectsBadOrigin() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest("POST", "/orders");
    req.addHeader("X-Requested-With", "XMLHttpRequest");
    req.addHeader("Origin", "http://evil.example");
    MockHttpServletResponse res = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    filter.doFilter(req, res, chain);
    assertEquals(403, res.getStatus());
    assertTrue(res.getContentAsString().contains("Origin not allowed"));
  }

  @Test
  void refererFallbackWhenNoOrigin() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest("PATCH", "/x");
    req.addHeader("X-Requested-With", "xmlhttprequest");
    req.addHeader("Referer", "http://localhost:5173/page");
    MockHttpServletResponse res = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    filter.doFilter(req, res, chain);
    verify(chain).doFilter(req, res);
  }

  @Test
  void wildcardCloudflareOrigin() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest("DELETE", "/x");
    req.addHeader("X-Requested-With", "XMLHttpRequest");
    req.addHeader("Origin", "https://abc.trycloudflare.com");
    MockHttpServletResponse res = new MockHttpServletResponse();
    FilterChain chain = mock(FilterChain.class);

    filter.doFilter(req, res, chain);
    verify(chain).doFilter(req, res);
  }

  @Test
  void postIsMutating() {
    assertFalse(filter.shouldNotFilter(new MockHttpServletRequest("POST", "/api")));
  }
}