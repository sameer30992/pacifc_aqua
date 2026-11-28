package com.pacificaqua.security;

import jakarta.servlet.http.HttpServletRequest;

public final class ClientIp {
  private ClientIp() {}

  public static String from(HttpServletRequest request) {
    String xff = request.getHeader("X-Forwarded-For");
    if (xff != null && !xff.isBlank()) {
      return xff.split(",")[0].trim();
    }
    String real = request.getHeader("X-Real-IP");
    if (real != null && !real.isBlank()) return real.trim();
    return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
  }
}
