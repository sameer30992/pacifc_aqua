package com.pacificaqua.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import com.pacificaqua.config.AppProperties;
import com.pacificaqua.repo.CustomerRepository;
import com.pacificaqua.repo.ProductRepository;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.test.TestMedia;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrphanMediaCleanupServiceTest {

  @TempDir Path tempDir;

  @Mock UserRepository users;
  @Mock CustomerRepository customers;
  @Mock ProductRepository products;

  AvatarStorageService storage;
  OrphanMediaCleanupService service;

  @BeforeEach
  void init() throws Exception {
    AppProperties props = new AppProperties();
    props.getUpload().setDir(tempDir.toString());
    storage = new AvatarStorageService(props);
    storage.init();
    service = new OrphanMediaCleanupService(storage, users, customers, products);
  }

  @Test
  void cleanupDeletesUnreferencedFile() throws Exception {
    String kept = storage.persist(TestMedia.tinyJpegDataUrl());
    String orphan = storage.persist(TestMedia.tinyJpegDataUrl());
    when(users.findAllAvatarPaths()).thenReturn(List.of(kept));
    when(customers.findAllAvatarPaths()).thenReturn(List.of());
    when(products.findAllImagePaths()).thenReturn(List.of());

    OrphanMediaCleanupService.CleanupResult result = service.cleanupOrphans();
    assertEquals(2, result.scanned());
    assertEquals(1, result.referenced());
    assertEquals(1, result.deleted());
    Path orphanFile =
        storage.root().resolve("avatars").resolve(orphan.substring(orphan.lastIndexOf('/') + 1));
    assertEquals(true, !Files.exists(orphanFile));
  }

  @Test
  void scheduledCleanupDoesNotThrow() {
    when(users.findAllAvatarPaths()).thenReturn(List.of());
    when(customers.findAllAvatarPaths()).thenReturn(List.of());
    when(products.findAllImagePaths()).thenReturn(List.of());
    service.scheduledCleanup();
  }
}