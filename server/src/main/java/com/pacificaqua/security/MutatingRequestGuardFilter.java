package com.pacificaqua.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacificaqua.common.ApiError;
import com.pacificaqua.config.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Blocks trivial CSRF / bot form posts:
 * - mutating methods need X-Requested-With (axios sets this)
 * - Origin/Referer must match allowed patterns when present
 */
@Component
@Order(20)
public class MutatingRequestGuardFilter extends OncePerRequestFilter {
  private static final Set<String> MUTATING = Set.of("POST", "PUT", "PATCH", "DELETE");
  private static final AntPathMatcher MATCHER = new AntPathMatcher();

  private final AppProperties props;
  private final ObjectMapper mapper;

  public MutatingRequestGuardFilter(AppProperties props, ObjectMapper mapper) {
    this.props = props;
    this.mapper = mapper;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String m = request.getMethod();
    if (m == null || !MUTATING.contains(m.toUpperCase(Locale.ROOT))) return true;
    String path = request.getRequestURI();
    // STOMP handshake may POST; skip ws
    return path != null && (path.startsWith("/ws") || path.startsWith("/error"));
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String xrw = request.getHeader("X-Requested-With");
    if (xrw == null || !xrw.equalsIgnoreCase("XMLHttpRequest")) {
      reject(response, 403, "FORBIDDEN", "Missing client header");
      return;
    }

    String origin = request.getHeader("Origin");
    String referer = request.getHeader("Referer");
    if (origin != null && !origin.isBlank() && !originAllowed(origin)) {
      reject(response, 403, "FORBIDDEN", "Origin not allowed");
      return;
    }
    if ((origin == null || origin.isBlank()) && referer != null && !referer.isBlank()) {
      if (!originAllowed(refererOrigin(referer))) {
        reject(response, 403, "FORBIDDEN", "Referer not allowed");
        return;
      }
    }

    filterChain.doFilter(request, response);
  }

  private boolean originAllowed(String origin) {
    if (origin == null || origin.isBlank()) return false;
    String o = origin.trim().toLowerCase(Locale.ROOT);
    List<String> patterns = Arrays.stream(props.getCors().getAllowedOrigins().split(","))
        .map(String::trim)
        .filter(s -> !s.isEmpty())
        .map(s -> s.toLowerCase(Locale.ROOT))
        .toList();
    for (String p : patterns) {
      if (p.contains("*")) {
        // https://*.trycloudflare.com → match host suffix
        if (hostMatchesPattern(o, p)) return true;
      } else if (o.equals(p) || o.startsWith(p + "/")) {
        return true;
      }
    }
    // same-host relative tools (no Origin on some same-origin)
    return false;
  }

  private static boolean hostMatchesPattern(String origin, String pattern) {
    // pattern like https://*.trycloudflare.com
    try {
      java.net.URI u = java.net.URI.create(origin);
      String host = u.getHost();
      if (host == null) return false;
      String pHost = java.net.URI.create(pattern.replace("*", "x")).getHost();
      if (pHost == null) return false;
      if (pHost.startsWith("x.")) {
        String suffix = pHost.substring(1); // .trycloudflare.com
        return host.endsWith(suffix) || host.equals(pHost.substring(2));
      }
      return MATCHER.match(pHost, host);
    } catch (Exception e) {
      return false;
    }
  }

  private static String refererOrigin(String referer) {
    try {
      java.net.URI u = java.net.URI.create(referer);
      if (u.getScheme() == null || u.getHost() == null) return referer;
      int port = u.getPort();
      if (port > 0 && port != 80 && port != 443) {
        return u.getScheme() + "://" + u.getHost() + ":" + port;
      }
      return u.getScheme() + "://" + u.getHost();
    } catch (Exception e) {
      return referer;
    }
  }

  private void reject(HttpServletResponse response, int status, String code, String message)
      throws IOException {
    response.setStatus(status);
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    mapper.writeValue(response.getWriter(), ApiError.of(code, message));
  }
}
