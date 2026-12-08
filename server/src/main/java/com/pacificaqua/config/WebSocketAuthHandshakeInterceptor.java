package com.pacificaqua.config;

import com.pacificaqua.auth.AuthCookieService;
import java.util.Map;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/** Copies the access cookie into WS session attrs for STOMP CONNECT auth. */
@Component
public class WebSocketAuthHandshakeInterceptor implements HandshakeInterceptor {
  private final AuthCookieService cookies;

  public WebSocketAuthHandshakeInterceptor(AuthCookieService cookies) {
    this.cookies = cookies;
  }

  @Override
  public boolean beforeHandshake(
      ServerHttpRequest request,
      ServerHttpResponse response,
      WebSocketHandler wsHandler,
      Map<String, Object> attributes) {
    if (request instanceof ServletServerHttpRequest servletRequest) {
      String access = cookies.read(servletRequest.getServletRequest(), AuthCookieService.ACCESS_COOKIE);
      if (access != null && !access.isBlank()) {
        attributes.put("paAccessCookie", access);
      }
    }
    return true;
  }

  @Override
  public void afterHandshake(
      ServerHttpRequest request,
      ServerHttpResponse response,
      WebSocketHandler wsHandler,
      Exception exception) {
    // no-op
  }
}
