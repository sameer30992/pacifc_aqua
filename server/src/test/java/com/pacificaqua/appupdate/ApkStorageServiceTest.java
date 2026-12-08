package com.pacificaqua.appupdate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.config.AppProperties;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

class ApkStorageServiceTest {

  @TempDir Path tempDir;

  ApkStorageService service;

  @BeforeEach
  void init() throws Exception {
    AppProperties props = new AppProperties();
    props.getUpload().setDir(tempDir.toString());
    service = new ApkStorageService(props);
    service.init();
  }

  @Test
  void storeWritesApk() throws Exception {
    MockMultipartFile file = new MockMultipartFile(
        "apk", "build.apk", "application/octet-stream", new byte[] {10, 20, 30});
    String path = service.store(4, file);
    assertEquals("/uploads/apks/pacific-aqua-field-4.apk", path);
    assertTrue(Files.exists(service.root().resolve("pacific-aqua-field-4.apk")));
  }

  @Test
  void storeRejectsNonApk() {
    MockMultipartFile file = new MockMultipartFile(
        "apk", "notes.txt", "text/plain", new byte[] {1});
    assertThrows(ApiException.class, () -> service.store(1, file));
  }

  @Test
  void openRejectsUnsafeName() {
    assertThrows(ApiException.class, () -> service.open("../evil.apk"));
  }

  @Test
  void openMissingThrowsNotFound() {
    assertThrows(ApiException.class, () -> service.open("missing.apk"));
  }

  @Test
  void openReturnsResource() throws Exception {
    MockMultipartFile file = new MockMultipartFile(
        "apk", "x.apk", "application/octet-stream", new byte[] {9});
    service.store(7, file);
    Resource res = service.open("pacific-aqua-field-7.apk");
    assertTrue(res.exists());
  }
}
