package com.pacificaqua.backup;

import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/backups")
@PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN')")
public class AdminBackupController {
  private static final MediaType GZIP_TYPE = MediaType.parseMediaType("application/gzip");

  private final BackupService backups;

  public AdminBackupController(BackupService backups) {
    this.backups = backups;
  }

  @GetMapping
  public List<BackupService.BackupInfo> list() {
    return backups.listBackups();
  }

  @PostMapping("/run")
  public BackupService.BackupRunResult run() {
    return backups.runBackup();
  }

  @GetMapping("/{filename:.+}")
  public ResponseEntity<Resource> download(@PathVariable String filename) {
    Resource body = backups.open(filename);
    return ResponseEntity.ok()
        .contentType(GZIP_TYPE)
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
        .body(body);
  }
}
