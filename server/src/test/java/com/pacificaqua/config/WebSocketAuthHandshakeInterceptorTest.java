package com.pacificaqua.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pacificaqua.auth.AuthCookieService;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.mock.web.MockHttpServletRequest;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WebSocketAuthHandshakeInterceptorTest {

  @Mock AuthCookieService cookies;
  @InjectMocks WebSocketAuthHandshakeInterceptor interceptor;

  @Test
  void beforeHandshakeCopiesAccessCookieToSessionAttributes() {
    MockHttpServletRequest servlet = new MockHttpServletRequest();
    servlet.setCookies(new Cookie("other", "x"), new Cookie(AuthCookieService.ACCESS_COOKIE, "jwt-1"));
    ServletServerHttpRequest request = new ServletServerHttpRequest(servlet);
    Map<String, Object> attrs = new HashMap<>();
    when(cookies.read(servlet, AuthCookieService.ACCESS_COOKIE)).thenReturn("jwt-1");

    assertTrue(interceptor.beforeHandshake(request, mock(ServerHttpResponse.class), null, attrs));
    assertEquals("jwt-1", attrs.get("paAccessCookie"));
  }

  @Test
  void afterHandshakeIsNoOp() {
    interceptor.afterHandshake(null, null, null, null);
  }
}