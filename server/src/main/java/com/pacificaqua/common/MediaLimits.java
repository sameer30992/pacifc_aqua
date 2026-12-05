package com.pacificaqua.common;

/** Max length for base64 data-URL image payloads (avatars / product images). */
public final class MediaLimits {
  /** ~2.5 MB of characters in the data URL string. */
  public static final int MAX_DATA_URL_CHARS = 2_500_000;
  public static final String MAX_LABEL = "2.5 MB";
  public static final String SIZE_MESSAGE = "must be under 2.5 MB";

  private MediaLimits() {}
}
