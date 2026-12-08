package com.pacificaqua.backup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;

@ExtendWith(MockitoExtension.class)
class AdminBackupControllerTest {

  @Mock BackupService backups;
  @InjectMocks AdminBackupController controller;

  @Test
  void listDelegates() {
    List<BackupService.BackupInfo> expected =
        List.of(new BackupService.BackupInfo("pacific_aqua_2026-04-09_020000.sql.gz", 10, Instant.now()));
    when(backups.listBackups()).thenReturn(expected);
    assertEquals(expected, controller.list());
  }

  @Test
  void runDelegates() {
    BackupService.BackupRunResult result =
        new BackupService.BackupRunResult(
            new BackupService.BackupInfo("pacific_aqua_2026-04-09_020000.sql.gz", 10, Instant.now()),
            0);
    when(backups.runBackup()).thenReturn(result);
    assertSame(result, controller.run());
  }

  @Test
  void downloadSetsHeaders() {
    Resource body = new ByteArrayResource(new byte[] {1, 2, 3});
    when(backups.open("pacific_aqua_2026-04-09_020000.sql.gz")).thenReturn(body);
    ResponseEntity<Resource> res = controller.download("pacific_aqua_2026-04-09_020000.sql.gz");
    assertEquals(body, res.getBody());
    assertEquals(
        "attachment; filename=\"pacific_aqua_2026-04-09_020000.sql.gz\"",
        res.getHeaders().getFirst("Content-Disposition"));
  }
}
