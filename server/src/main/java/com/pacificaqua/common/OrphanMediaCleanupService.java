package com.pacificaqua.common;

import com.pacificaqua.repo.CustomerRepository;
import com.pacificaqua.repo.ProductRepository;
import com.pacificaqua.repo.UserRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Deletes upload files under {@code /uploads/avatars} and {@code /uploads/products}
 * that are not referenced by any user, customer, or product row.
 */
@Service
public class OrphanMediaCleanupService {
  private static final Logger log = LoggerFactory.getLogger(OrphanMediaCleanupService.class);

  private final AvatarStorageService storage;
  private final UserRepository users;
  private final CustomerRepository customers;
  private final ProductRepository products;

  public OrphanMediaCleanupService(
      AvatarStorageService storage,
      UserRepository users,
      CustomerRepository customers,
      ProductRepository products) {
    this.storage = storage;
    this.users = users;
    this.customers = customers;
    this.products = products;
  }

  /** Nightly sweep (03:15 server time). */
  @Scheduled(cron = "0 15 3 * * *")
  public void scheduledCleanup() {
    CleanupResult result = cleanupOrphans();
    if (result.deleted() > 0 || result.errors() > 0) {
      log.info(
          "Orphan media cleanup: scanned={}, referenced={}, deleted={}, freedBytes={}, errors={}",
          result.scanned(),
          result.referenced(),
          result.deleted(),
          result.freedBytes(),
          result.errors());
    }
  }

  public CleanupResult cleanupOrphans() {
    Set<String> referenced = new HashSet<>();
    addManaged(referenced, users.findAllAvatarPaths());
    addManaged(referenced, customers.findAllAvatarPaths());
    addManaged(referenced, products.findAllImagePaths());

    int scanned = 0;
    int deleted = 0;
    int errors = 0;
    long freed = 0L;

    try (Stream<Path> files = storage.listManagedFiles()) {
      List<Path> list = files.toList();
      for (Path file : list) {
        scanned++;
        String publicPath = storage.toPublicPath(file);
        if (referenced.contains(publicPath)) continue;
        try {
          long size = Files.size(file);
          if (Files.deleteIfExists(file)) {
            deleted++;
            freed += size;
            log.info("Removed orphan upload {}", publicPath);
          }
        } catch (IOException e) {
          errors++;
          log.warn("Failed to remove orphan {}: {}", publicPath, e.toString());
        }
      }
    } catch (IOException e) {
      log.error("Orphan media scan failed: {}", e.toString());
      return new CleanupResult(0, referenced.size(), 0, 0L, 1);
    }

    return new CleanupResult(scanned, referenced.size(), deleted, freed, errors);
  }

  private void addManaged(Set<String> out, List<String> paths) {
    if (paths == null) return;
    for (String path : paths) {
      if (path == null || path.isBlank()) continue;
      String normalized = path.trim().startsWith("/") ? path.trim() : "/" + path.trim();
      if (storage.isManagedUpload(normalized)) {
        out.add(normalized);
      }
    }
  }

  public record CleanupResult(int scanned, int referenced, int deleted, long freedBytes, int errors) {}
}
