package com.pacificaqua.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pacificaqua.config.AppProperties;
import com.pacificaqua.test.TestMedia;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvatarStorageServiceTest {

  @TempDir Path tempDir;

  AvatarStorageService service;

  @BeforeEach
  void init() throws Exception {
    AppProperties props = new AppProperties();
    props.getUpload().setDir(tempDir.toString());
    service = new AvatarStorageService(props);
    service.init();
  }

  @Test
  void persistDataUrlWritesFile() {
    String path = service.persist(TestMedia.tinyJpegDataUrl());
    assertTrue(path.startsWith("/uploads/avatars/"));
    assertTrue(Files.exists(service.root().resolve("avatars").resolve(path.substring(path.lastIndexOf('/') + 1))));
  }

  @Test
  void persistExistingAssetPath() {
    assertEquals("/assets/seed/jar.png", service.persistProduct("assets/seed/jar.png"));
  }

  @Test
  void persistBlankClears() {
    assertNull(service.persist("  "));
  }

  @Test
  void rejectInvalidPath() {
    assertThrows(ApiException.class, () -> service.persist("/uploads/../evil.jpg"));
  }

  @Test
  void isManagedUploadAndDelete() throws Exception {
    String path = service.persist(TestMedia.tinyJpegDataUrl());
    assertTrue(service.isManagedUpload(path));
    service.deleteIfManaged(path);
    Path file = service.root().resolve("avatars").resolve(path.substring(path.lastIndexOf('/') + 1));
    assertTrue(!Files.exists(file) || Files.notExists(file));
  }

  @Test
  void toPublicPath() throws Exception {
    Path file = service.root().resolve("avatars").resolve("abc.jpg");
    Files.write(file, new byte[] {1});
    assertEquals("/uploads/avatars/abc.jpg", service.toPublicPath(file));
  }
}