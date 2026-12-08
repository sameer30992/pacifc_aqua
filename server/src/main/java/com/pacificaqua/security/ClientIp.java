package com.pacificaqua.security;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Client IP for rate limits / lockouts.
 *
 * <p>Uses the servlet remote address only. With {@code server.forward-headers-strategy=framework}
 * and a trusted reverse proxy (Caddy), Spring rewrites remoteAddr from X-Forwarded-For.
 * Never trust the raw client-supplied XFF header here — that bypasses lockouts.
 */
public final class ClientIp {
  private ClientIp() {}

  public static String from(HttpServletRequest request) {
    String addr = request.getRemoteAddr();
    return addr == null || addr.isBlank() ? "unknown" : addr;
  }
}
