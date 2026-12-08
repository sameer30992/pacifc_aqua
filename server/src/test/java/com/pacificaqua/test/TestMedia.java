package com.pacificaqua.test;

import java.util.Base64;

public final class TestMedia {
  private TestMedia() {}

  /** Minimal JPEG bytes that pass {@code AvatarStorageService} sniffing. */
  public static String tinyJpegDataUrl() {
    byte[] jpeg = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9};
    return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpeg);
  }
}