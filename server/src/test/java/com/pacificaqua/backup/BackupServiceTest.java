package com.pacificaqua.backup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.config.AppProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.core.io.Resource;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BackupServiceTest {

  @TempDir Path tmp;
  @Mock MysqldumpRunner runner;

  AppProperties props;
  Clock clock;
  BackupService service;

  @BeforeEach
  void setUp() throws Exception {
    props = new AppProperties();
    props.getBackup().setDir(tmp.toString());
    props.getBackup().setRetainCount(3);
    props.getBackup().setEnabled(true);
    props.getBackup().setMysqldumpPath("mysqldump");
    clock = Clock.fixed(Instant.parse("2026-04-09T02:00:00Z"), ZoneId.of("Asia/Kolkata"));
    service =
        new BackupService(
            props,
            runner,
            clock,
            "jdbc:mysql://mysql:3306/pacific_aqua?useSSL=false",
            "pacific",
            "pacific");
    service.init();
  }

  @Test
  void runBackupCreatesFileAndListsIt() throws Exception {
    doAnswer(
            inv -> {
              Path target = inv.getArgument(6);
              writeGzip(target, "-- dump\n");
              return null;
            })
        .when(runner)
        .dumpToGzip(
            anyString(),
            anyString(),
            anyInt(),
            anyString(),
            anyString(),
            anyString(),
            any(),
            nullable(String.class));

    BackupService.BackupRunResult result = service.runBackup();
    assertEquals("pacific_aqua_2026-04-09_073000.sql.gz", result.file().filename());
    assertTrue(result.file().sizeBytes() > 0);
    assertEquals(1, service.listBackups().size());
    verify(runner)
        .dumpToGzip(
            eq("mysqldump"),
            eq("mysql"),
            eq(3306),
            eq("pacific"),
            eq("pacific"),
            eq("pacific_aqua"),
            any(),
            nullable(String.class));
  }

  @Test
  void openAndDownloadRejectBadNames() throws Exception {
    Path good = tmp.resolve("pacific_aqua_2026-04-09_020000.sql.gz");
    writeGzip(good, "ok");
    Resource res = service.open("pacific_aqua_2026-04-09_020000.sql.gz");
    assertTrue(res.exists());

    assertThrows(ApiException.class, () -> service.open("../secret.sql.gz"));
    assertThrows(ApiException.class, () -> service.open("nope.sql"));
    assertThrows(ApiException.class, () -> service.open("pacific_aqua_2099-01-01_000000.sql.gz"));
  }

  @Test
  void pruneKeepsOnlyNewestN() throws Exception {
    props.getBackup().setRetainCount(3);
    Path a = tmp.resolve("pacific_aqua_2026-01-01_010000.sql.gz");
    Path b = tmp.resolve("pacific_aqua_2026-02-01_010000.sql.gz");
    Path c = tmp.resolve("pacific_aqua_2026-03-01_010000.sql.gz");
    Path d = tmp.resolve("pacific_aqua_2026-04-01_010000.sql.gz");
    writeGzip(a, "a");
    writeGzip(b, "b");
    writeGzip(c, "c");
    writeGzip(d, "d");
    Files.setLastModifiedTime(a, FileTime.from(Instant.parse("2026-01-01T01:00:00Z")));
    Files.setLastModifiedTime(b, FileTime.from(Instant.parse("2026-02-01T01:00:00Z")));
    Files.setLastModifiedTime(c, FileTime.from(Instant.parse("2026-03-01T01:00:00Z")));
    Files.setLastModifiedTime(d, FileTime.from(Instant.parse("2026-04-01T01:00:00Z")));

    assertEquals(1, service.pruneOldBackups());
    assertTrue(Files.notExists(a));
    assertTrue(Files.exists(b));
    assertTrue(Files.exists(c));
    assertTrue(Files.exists(d));
  }

  @Test
  void runBackupDisabledAndConflict() throws Exception {
    props.getBackup().setEnabled(false);
    assertThrows(ApiException.class, () -> service.runBackup());
    verify(runner, never())
        .dumpToGzip(
            anyString(),
            anyString(),
            anyInt(),
            anyString(),
            anyString(),
            anyString(),
            any(),
            nullable(String.class));

    props.getBackup().setEnabled(true);
    doAnswer(
            inv -> {
              // Simulate concurrent call while first is running
              assertThrows(ApiException.class, () -> service.runBackup());
              Path target = inv.getArgument(6);
              writeGzip(target, "x");
              return null;
            })
        .when(runner)
        .dumpToGzip(
            anyString(),
            anyString(),
            anyInt(),
            anyString(),
            anyString(),
            anyString(),
            any(),
            nullable(String.class));
    service.runBackup();
  }

  @Test
  void runBackupWrapsRunnerFailure() throws Exception {
    doThrow(new IOException("mysqldump missing"))
        .when(runner)
        .dumpToGzip(
            anyString(),
            anyString(),
            anyInt(),
            anyString(),
            anyString(),
            anyString(),
            any(),
            nullable(String.class));
    ApiException ex = assertThrows(ApiException.class, () -> service.runBackup());
    assertEquals("BACKUP_FAILED", ex.getCode());
  }

  @Test
  void scheduledSkipsWhenDisabledAndSwallowsFailures() throws Exception {
    props.getBackup().setEnabled(false);
    service.runScheduledBackup();
    verify(runner, never())
        .dumpToGzip(
            anyString(),
            anyString(),
            anyInt(),
            anyString(),
            anyString(),
            anyString(),
            any(),
            nullable(String.class));

    props.getBackup().setEnabled(true);
    doThrow(new IOException("fail"))
        .when(runner)
        .dumpToGzip(
            anyString(),
            anyString(),
            anyInt(),
            anyString(),
            anyString(),
            anyString(),
            any(),
            nullable(String.class));
    service.runScheduledBackup();
  }

  @Test
  void scheduledWarnsOnConflictAndSwallowsRuntime() throws Exception {
    doAnswer(
            inv -> {
              service.runScheduledBackup();
              Path target = inv.getArgument(6);
              writeGzip(target, "ok");
              return null;
            })
        .when(runner)
        .dumpToGzip(
            anyString(),
            anyString(),
            anyInt(),
            anyString(),
            anyString(),
            anyString(),
            any(),
            nullable(String.class));
    service.runBackup();

    doThrow(new RuntimeException("boom"))
        .when(runner)
        .dumpToGzip(
            anyString(),
            anyString(),
            anyInt(),
            anyString(),
            anyString(),
            anyString(),
            any(),
            nullable(String.class));
    service.runScheduledBackup();
  }

  @Test
  void runBackupInterruptedAndBadJdbc() throws Exception {
    doThrow(new InterruptedException("stop"))
        .when(runner)
        .dumpToGzip(
            anyString(),
            anyString(),
            anyInt(),
            anyString(),
            anyString(),
            anyString(),
            any(),
            nullable(String.class));
    ApiException interrupted = assertThrows(ApiException.class, () -> service.runBackup());
    assertEquals("BACKUP_FAILED", interrupted.getCode());

    BackupService badUrl =
        new BackupService(
            props, runner, clock, "jdbc:postgres://x/y", "pacific", "pacific");
    badUrl.init();
    ApiException bad = assertThrows(ApiException.class, () -> badUrl.runBackup());
    assertEquals("BACKUP_FAILED", bad.getCode());
  }

  @Test
  void pruneSkipsJunkAndClampsRetainCount() throws Exception {
    props.getBackup().setRetainCount(0); // clamped to 1
    Path junk = tmp.resolve("notes.txt");
    Files.writeString(junk, "nope");
    Path older = tmp.resolve("pacific_aqua_2026-04-07_020000.sql.gz");
    Path keep = tmp.resolve("pacific_aqua_2026-04-08_020000.sql.gz");
    writeGzip(older, "older");
    writeGzip(keep, "keep");
    Files.setLastModifiedTime(older, FileTime.from(Instant.parse("2026-04-07T02:00:00Z")));
    Files.setLastModifiedTime(keep, FileTime.from(Instant.parse("2026-04-08T02:00:00Z")));
    assertEquals(1, service.pruneOldBackups());
    assertTrue(Files.exists(junk));
    assertTrue(Files.notExists(older));
    assertTrue(Files.exists(keep));
  }

  @Test
  void listFailsWhenRootIsNotDirectory() throws Exception {
    assertEquals(tmp.toAbsolutePath().normalize(), service.root());
    java.lang.reflect.Field field = BackupService.class.getDeclaredField("backupRoot");
    field.setAccessible(true);
    Path notDir = tmp.resolve("file-not-dir");
    Files.writeString(notDir, "x");
    field.set(service, notDir);
    ApiException listEx = assertThrows(ApiException.class, () -> service.listBackups());
    assertEquals("BACKUP_LIST_FAILED", listEx.getCode());

    field.set(service, null);
    ApiException ready = assertThrows(ApiException.class, () -> service.listBackups());
    assertEquals("BACKUP_NOT_READY", ready.getCode());
  }

  private static void writeGzip(Path target, String text) throws IOException {
    try (GZIPOutputStream gz = new GZIPOutputStream(Files.newOutputStream(target))) {
      gz.write(text.getBytes(StandardCharsets.UTF_8));
    }
  }
}
