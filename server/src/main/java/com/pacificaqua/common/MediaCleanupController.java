package com.pacificaqua.common;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/media")
public class MediaCleanupController {
  private final OrphanMediaCleanupService cleanup;

  public MediaCleanupController(OrphanMediaCleanupService cleanup) {
    this.cleanup = cleanup;
  }

  /** Manual orphan sweep — office staff only. */
  @PostMapping("/cleanup-orphans")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN')")
  public OrphanMediaCleanupService.CleanupResult cleanupOrphans() {
    return cleanup.cleanupOrphans();
  }
}
