package com.pacificaqua.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacificaqua.common.ApiError;
import com.pacificaqua.common.ApiException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Rate-limit login / refresh (and legacy signup path) by IP. */
@Component
@Order(15)
public class AuthAbuseFilter extends OncePerRequestFilter {
  private final AuthRateLimiter limiter;
  private final ObjectMapper mapper;

  public AuthAbuseFilter(AuthRateLimiter limiter, ObjectMapper mapper) {
    this.limiter = limiter;
    this.mapper = mapper;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String path = request.getRequestURI();
    return path == null
        || !(path.equals("/auth/login") || path.equals("/auth/signup") || path.equals("/auth/refresh"));
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String ip = ClientIp.from(request);
    String path = request.getRequestURI();
    try {
      if ("/auth/login".equals(path)) {
        limiter.check("login:" + ip, 30, 15 * 60_000L);
      } else if ("/auth/signup".equals(path)) {
        limiter.check("signup:" + ip, 10, 60 * 60_000L);
      } else if ("/auth/refresh".equals(path)) {
        limiter.check("refresh:" + ip, 120, 15 * 60_000L);
      }
      filterChain.doFilter(request, response);
    } catch (ApiException ex) {
      response.setStatus(ex.getStatus().value());
      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
      mapper.writeValue(response.getWriter(), ApiError.of(ex.getCode(), ex.getMessage()));
    }
  }
}