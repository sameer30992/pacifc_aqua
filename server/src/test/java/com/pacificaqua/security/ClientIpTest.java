package com.pacificaqua.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpTest {

  @Test
  void fromUsesRemoteAddr() {
    MockHttpServletRequest req = new MockHttpServletRequest();
    req.setRemoteAddr("203.0.113.5");
    assertEquals("203.0.113.5", ClientIp.from(req));
  }

  @Test
  void fromUnknownWhenMissing() {
    MockHttpServletRequest req = new MockHttpServletRequest();
    req.setRemoteAddr(null);
    assertEquals("unknown", ClientIp.from(req));
    req.setRemoteAddr("  ");
    assertEquals("unknown", ClientIp.from(req));
  }
}