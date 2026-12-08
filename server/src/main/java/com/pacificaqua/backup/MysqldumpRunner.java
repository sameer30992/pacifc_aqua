package com.pacificaqua.backup;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.zip.GZIPOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Runs {@code mysqldump} (local binary or {@code docker exec}) into a gzip file. */
@Component
public class MysqldumpRunner {
  private static final Logger log = LoggerFactory.getLogger(MysqldumpRunner.class);
  static final String LOCAL_MYSQL_CONTAINER = "pacific-aqua-mysql-local";

  private final Function<ProcessBuilder, Process> processStarter;

  public MysqldumpRunner() {
    this(pb -> {
      try {
        return pb.start();
      } catch (IOException e) {
        throw new UncheckedIo(e);
      }
    });
  }

  /** Test seam — inject a fake {@link Process} starter. */
  MysqldumpRunner(Function<ProcessBuilder, Process> processStarter) {
    this.processStarter = processStarter;
  }

  public void dumpToGzip(
      String mysqldumpBin,
      String host,
      int port,
      String user,
      String password,
      String database,
      Path targetGz,
      String dockerContainer)
      throws IOException, InterruptedException {
    Path parent = targetGz.getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }

    String configured = dockerContainer == null ? "" : dockerContainer.trim();
    if (!configured.isEmpty()) {
      execute(buildDockerCommand(configured, user, password, database), null, targetGz);
      return;
    }

    try {
      execute(
          buildLocalCommand(mysqldumpBin, host, port, user, database), password, targetGz);
    } catch (IOException e) {
      if (!isMissingBinary(e) || !isLoopback(host)) {
        throw e;
      }
      log.warn(
          "mysqldump not on PATH; falling back to docker exec {} ({})",
          LOCAL_MYSQL_CONTAINER,
          e.getMessage());
      execute(
          buildDockerCommand(LOCAL_MYSQL_CONTAINER, user, password, database), null, targetGz);
    }
  }

  private void execute(List<String> cmd, String localMysqlPwd, Path targetGz)
      throws IOException, InterruptedException {
    ProcessBuilder pb = new ProcessBuilder(cmd);
    pb.redirectError(ProcessBuilder.Redirect.PIPE);
    if (localMysqlPwd != null) {
      pb.environment().put("MYSQL_PWD", localMysqlPwd);
    }

    Process process;
    try {
      process = processStarter.apply(pb);
    } catch (UncheckedIo e) {
      throw e.io;
    }

    try {
      long copied;
      try (InputStream in = process.getInputStream();
          OutputStream fileOut = Files.newOutputStream(targetGz);
          GZIPOutputStream gz = new GZIPOutputStream(fileOut)) {
        copied = in.transferTo(gz);
      }

      String stderr = new String(process.getErrorStream().readAllBytes());
      boolean finished = process.waitFor(30, TimeUnit.MINUTES);
      if (!finished) {
        process.destroyForcibly();
        throw new IOException("mysqldump timed out after 30 minutes");
      }
      int code = process.exitValue();
      if (code != 0) {
        Files.deleteIfExists(targetGz);
        String detail = stderr.isBlank() ? ("exit " + code) : stderr.trim();
        throw new IOException("mysqldump failed: " + detail);
      }
      if (copied == 0 || !Files.isRegularFile(targetGz)) {
        Files.deleteIfExists(targetGz);
        throw new IOException("mysqldump produced an empty backup file");
      }
    } catch (IOException | InterruptedException e) {
      Files.deleteIfExists(targetGz);
      throw e;
    } finally {
      process.destroyForcibly();
    }
  }

  static List<String> buildLocalCommand(
      String mysqldumpBin, String host, int port, String user, String database) {
    List<String> cmd = new ArrayList<>();
    cmd.add(mysqldumpBin == null || mysqldumpBin.isBlank() ? "mysqldump" : mysqldumpBin.trim());
    cmd.add("-h");
    cmd.add(host);
    cmd.add("-P");
    cmd.add(String.valueOf(port));
    cmd.add("-u");
    cmd.add(user);
    cmd.add("--single-transaction");
    cmd.add("--routines");
    cmd.add("--triggers");
    cmd.add("--databases");
    cmd.add(database);
    return cmd;
  }

  static List<String> buildDockerCommand(
      String container, String user, String password, String database) {
    List<String> cmd = new ArrayList<>();
    cmd.add("docker");
    cmd.add("exec");
    cmd.add("-e");
    cmd.add("MYSQL_PWD=" + (password == null ? "" : password));
    cmd.add(container);
    cmd.add("mysqldump");
    cmd.add("-h");
    cmd.add("127.0.0.1");
    cmd.add("-u");
    cmd.add(user);
    cmd.add("--single-transaction");
    cmd.add("--routines");
    cmd.add("--triggers");
    cmd.add("--databases");
    cmd.add(database);
    return cmd;
  }

  static boolean isLoopback(String host) {
    if (host == null || host.isBlank()) return false;
    String h = host.trim().toLowerCase(Locale.ROOT);
    return "127.0.0.1".equals(h) || "localhost".equals(h) || "::1".equals(h);
  }

  static boolean isMissingBinary(IOException e) {
    String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase(Locale.ROOT);
    return msg.contains("error=2")
        || msg.contains("cannot find the file")
        || msg.contains("no such file")
        || msg.contains("cannot run program");
  }

  /** Visible for tests that simulate {@link ProcessBuilder#start()} failures. */
  static RuntimeException uncheckedIo(IOException io) {
    return new UncheckedIo(io);
  }

  private static final class UncheckedIo extends RuntimeException {
    private final IOException io;

    UncheckedIo(IOException io) {
      super(io);
      this.io = io;
    }
  }
}
