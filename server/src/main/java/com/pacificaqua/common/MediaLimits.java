package com.pacificaqua.common;

/** Max size for avatar / product image payloads. */
public final class MediaLimits {
  /** Decoded binary size on disk. */
  public static final int MAX_BYTES = 100 * 1024; // 100 KB

  /**
   * Max length of a browser data-URL string (base64 is ~4/3 of binary + header).
   * Kept slightly above 100 KB encoded so the binary check is the real gate.
   */
  public static final int MAX_DATA_URL_CHARS = 140_000;

  public static final String MAX_LABEL = "100 KB";
  public static final String SIZE_MESSAGE = "Image must be under 100 KB";

  private MediaLimits() {}
}
