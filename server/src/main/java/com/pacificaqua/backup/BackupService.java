package com.pacificaqua.backup;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.config.AppProperties;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class BackupService {
  private static final Logger log = LoggerFactory.getLogger(BackupService.class);
  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
  private static final DateTimeFormatter FILE_TS =
      DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss").withZone(ZONE);
  private static final Pattern SAFE_NAME =
      Pattern.compile("^pacific_aqua_\\d{4}-\\d{2}-\\d{2}_\\d{6}\\.sql\\.gz$");

  private final AppProperties props;
  private final MysqldumpRunner runner;
  private final Clock clock;
  private final String jdbcUrl;
  private final String dbUser;
  private final String dbPassword;
  private final AtomicBoolean running = new AtomicBoolean(false);

  private Path backupRoot;

  public BackupService(
      AppProperties props,
      MysqldumpRunner runner,
      Clock clock,
      @Value("${spring.datasource.url}") String jdbcUrl,
      @Value("${spring.datasource.username}") String dbUser,
      @Value("${spring.datasource.password}") String dbPassword) {
    this.props = props;
    this.runner = runner;
    this.clock = clock;
    this.jdbcUrl = jdbcUrl;
    this.dbUser = dbUser;
    this.dbPassword = dbPassword;
  }

  @PostConstruct
  void init() throws IOException {
    backupRoot = Path.of(props.getBackup().getDir()).toAbsolutePath().normalize();
    Files.createDirectories(backupRoot);
  }

  Path root() {
    return backupRoot;
  }

  public List<BackupInfo> listBackups() {
    ensureRoot();
    try (Stream<Path> stream = Files.list(backupRoot)) {
      return stream
          .filter(Files::isRegularFile)
          .filter(p -> SAFE_NAME.matcher(p.getFileName().toString()).matches())
          .map(this::toInfo)
          .sorted(Comparator.comparing(BackupInfo::modifiedAt).reversed())
          .toList();
    } catch (IOException e) {
      throw new ApiException(
          HttpStatus.INTERNAL_SERVER_ERROR, "BACKUP_LIST_FAILED", "Could not list backups");
    }
  }

  public Resource open(String filename) {
    Path file = resolveSafe(filename);
    if (!Files.isRegularFile(file)) {
      throw ApiException.notFound("Backup not found");
    }
    return new FileSystemResource(file);
  }

  public BackupRunResult runBackup() {
    if (!props.getBackup().isEnabled()) {
      throw ApiException.badRequest("Backups are disabled");
    }
    if (!running.compareAndSet(false, true)) {
      throw ApiException.conflict("A backup is already running");
    }
    try {
      ensureRoot();
      try {
        JdbcMysqlEndpoint ep = JdbcMysqlEndpoint.parse(jdbcUrl);
        String stamp = FILE_TS.format(Instant.now(clock));
        String filename = "pacific_aqua_" + stamp + ".sql.gz";
        Path target = backupRoot.resolve(filename).normalize();
        if (!target.startsWith(backupRoot)) {
          throw ApiException.badRequest("Invalid backup path");
        }

        runner.dumpToGzip(
            props.getBackup().getMysqldumpPath(),
            ep.host(),
            ep.port(),
            dbUser,
            dbPassword,
            ep.database(),
            target,
            props.getBackup().getDockerContainer());

        int pruned = pruneOldBackups();
        BackupInfo info = toInfo(target);
        log.info(
            "MySQL backup created: {} ({} bytes), pruned={}", filename, info.sizeBytes(), pruned);
        return new BackupRunResult(info, pruned);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new ApiException(
            HttpStatus.INTERNAL_SERVER_ERROR, "BACKUP_FAILED", "Backup interrupted");
      } catch (IOException | IllegalArgumentException e) {
        log.error("MySQL backup failed: {}", e.toString());
        throw new ApiException(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "BACKUP_FAILED",
            "Backup failed: " + e.getMessage());
      }
    } finally {
      running.set(false);
    }
  }

  /** Scheduled entry — logs failures, never throws. */
  public void runScheduledBackup() {
    if (!props.getBackup().isEnabled()) {
      return;
    }
    try {
      runBackup();
    } catch (ApiException e) {
      if ("BACKUP_FAILED".equals(e.getCode()) || "BACKUP_LIST_FAILED".equals(e.getCode())) {
        log.error("Scheduled MySQL backup failed: {}", e.getMessage());
      } else {
        log.warn("Scheduled MySQL backup skipped: {}", e.getMessage());
      }
    } catch (RuntimeException e) {
      log.error("Scheduled MySQL backup failed: {}", e.toString());
    }
  }

  int pruneOldBackups() {
    int keep = Math.max(1, props.getBackup().getRetainCount());
    int pruned = 0;
    try (Stream<Path> stream = Files.list(backupRoot)) {
      List<Path> backups =
          stream
              .filter(Files::isRegularFile)
              .filter(p -> SAFE_NAME.matcher(p.getFileName().toString()).matches())
              .sorted(
                  Comparator.comparing(
                          (Path p) -> {
                            try {
                              return Files.getLastModifiedTime(p).toInstant();
                            } catch (IOException e) {
                              return Instant.EPOCH;
                            }
                          })
                      .reversed())
              .toList();
      for (int i = keep; i < backups.size(); i++) {
        Path path = backups.get(i);
        try {
          if (Files.deleteIfExists(path)) {
            pruned++;
            log.info("Pruned old backup {}", path.getFileName());
          }
        } catch (IOException e) {
          log.warn("Failed to prune {}: {}", path.getFileName(), e.toString());
        }
      }
    } catch (IOException e) {
      log.warn("Backup prune scan failed: {}", e.toString());
    }
    return pruned;
  }

  private Path resolveSafe(String filename) {
    if (filename == null || !SAFE_NAME.matcher(filename).matches()) {
      throw ApiException.badRequest("Invalid backup filename");
    }
    ensureRoot();
    Path file = backupRoot.resolve(filename).normalize();
    if (!file.startsWith(backupRoot)) {
      throw ApiException.badRequest("Invalid backup filename");
    }
    return file;
  }

  private BackupInfo toInfo(Path path) {
    try {
      long size = Files.size(path);
      Instant modified = Files.getLastModifiedTime(path).toInstant();
      return new BackupInfo(path.getFileName().toString(), size, modified);
    } catch (IOException e) {
      throw new ApiException(
          HttpStatus.INTERNAL_SERVER_ERROR, "BACKUP_LIST_FAILED", "Could not read backup metadata");
    }
  }

  private void ensureRoot() {
    if (backupRoot == null) {
      throw new ApiException(
          HttpStatus.INTERNAL_SERVER_ERROR, "BACKUP_NOT_READY", "Backup directory not initialized");
    }
  }

  public record BackupInfo(String filename, long sizeBytes, Instant modifiedAt) {}

  public record BackupRunResult(BackupInfo file, int pruned) {}
}
