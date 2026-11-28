package com.pacificaqua.common;

import java.util.regex.Pattern;

/** Strip control chars / obvious script payloads from free-text fields. */
public final class TextSanitizer {
  private static final Pattern CTRL = Pattern.compile("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]");
  private static final Pattern SCRIPTISH = Pattern.compile(
      "(?i)<\\s*/?\\s*(script|iframe|object|embed|link|meta|svg|form)[\\s>]|javascript\\s*:|on\\w+\\s*=");

  private TextSanitizer() {}

  public static String clean(String raw) {
    if (raw == null) return null;
    String s = CTRL.matcher(raw).replaceAll("").trim();
    if (s.isEmpty()) return null;
    if (SCRIPTISH.matcher(s).find()) {
      throw ApiException.badRequest("Invalid characters in text");
    }
    return s;
  }

  public static String cleanRequired(String raw, String field) {
    String s = clean(raw);
    if (s == null || s.isBlank()) {
      throw ApiException.badRequest(field + " is required");
    }
    return s;
  }
}
