package com.pacificaqua.backup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MysqldumpRunnerTest {

  @TempDir Path tmp;

  @Test
  void dumpToGzipWritesCompressedSql() throws Exception {
    AtomicReference<ProcessBuilder> seen = new AtomicReference<>();
    byte[] sql = "-- MySQL dump\nCREATE DATABASE pacific_aqua;\n".getBytes(StandardCharsets.UTF_8);
    MysqldumpRunner runner =
        new MysqldumpRunner(
            pb -> {
              seen.set(pb);
              return new FakeProcess(sql, "", 0);
            });

    Path out = tmp.resolve("pacific_aqua_2026-04-09_020000.sql.gz");
    runner.dumpToGzip("mysqldump", "mysql", 3306, "pacific", "secret", "pacific_aqua", out, "");

    assertTrue(Files.isRegularFile(out));
    assertTrue(Files.size(out) > 0);
    assertEquals("secret", seen.get().environment().get("MYSQL_PWD"));
    assertEquals("mysqldump", seen.get().command().get(0));
    assertTrue(seen.get().command().contains("--single-transaction"));

    try (InputStream raw = Files.newInputStream(out);
        GZIPInputStream gz = new GZIPInputStream(raw)) {
      String text = new String(gz.readAllBytes(), StandardCharsets.UTF_8);
      assertTrue(text.contains("CREATE DATABASE"));
    }
  }

  @Test
  void dumpViaConfiguredDockerContainer() throws Exception {
    AtomicReference<ProcessBuilder> seen = new AtomicReference<>();
    byte[] sql = "CREATE DATABASE x;\n".getBytes(StandardCharsets.UTF_8);
    MysqldumpRunner runner =
        new MysqldumpRunner(
            pb -> {
              seen.set(pb);
              return new FakeProcess(sql, "", 0);
            });

    Path out = tmp.resolve("pacific_aqua_2026-04-09_020000.sql.gz");
    runner.dumpToGzip(
        "mysqldump", "127.0.0.1", 3307, "pacific", "secret", "pacific_aqua", out, "my-mysql");

    List<String> cmd = seen.get().command();
    assertEquals("docker", cmd.get(0));
    assertTrue(cmd.contains("my-mysql"));
    assertTrue(cmd.contains("MYSQL_PWD=secret"));
    assertFalse(seen.get().environment().containsKey("MYSQL_PWD"));
  }

  @Test
  void fallsBackToDockerExecOnMissingBinary() throws Exception {
    List<List<String>> cmds = new ArrayList<>();
    byte[] sql = "ok\n".getBytes(StandardCharsets.UTF_8);

    MysqldumpRunner runner =
        new MysqldumpRunner(
            pb -> {
              cmds.add(List.copyOf(pb.command()));
              if ("mysqldump".equals(pb.command().get(0))) {
                throw MysqldumpRunner.uncheckedIo(
                    new IOException(
                        "Cannot run program \"mysqldump\": CreateProcess error=2, The system cannot find the file specified"));
              }
              return new FakeProcess(sql, "", 0);
            });

    Path out = tmp.resolve("pacific_aqua_2026-04-09_020000.sql.gz");
    runner.dumpToGzip("mysqldump", "127.0.0.1", 3307, "pacific", "pw", "pacific_aqua", out, null);

    assertEquals(2, cmds.size());
    assertEquals("mysqldump", cmds.get(0).get(0));
    assertEquals("docker", cmds.get(1).get(0));
    assertTrue(cmds.get(1).contains(MysqldumpRunner.LOCAL_MYSQL_CONTAINER));
    assertTrue(Files.isRegularFile(out));
  }

  @Test
  void dumpFailsOnNonZeroExit() {
    MysqldumpRunner runner = new MysqldumpRunner(pb -> new FakeProcess(new byte[0], "boom", 2));
    Path out = tmp.resolve("pacific_aqua_2026-04-09_020000.sql.gz");
    IOException ex =
        assertThrows(
            IOException.class,
            () -> runner.dumpToGzip("mysqldump", "h", 3306, "u", "p", "db", out, ""));
    assertTrue(ex.getMessage().contains("boom"));
    assertTrue(Files.notExists(out));
  }

  @Test
  void dumpFailsOnEmptyOutput() {
    MysqldumpRunner runner = new MysqldumpRunner(pb -> new FakeProcess(new byte[0], "", 0));
    Path out = tmp.resolve("pacific_aqua_2026-04-09_020000.sql.gz");
    assertThrows(
        IOException.class,
        () -> runner.dumpToGzip("mysqldump", "h", 3306, "u", "p", "db", out, ""));
    assertTrue(Files.notExists(out));
  }

  @Test
  void blankBinaryDefaultsAndTimeout() {
    AtomicReference<ProcessBuilder> seen = new AtomicReference<>();
    MysqldumpRunner runner =
        new MysqldumpRunner(
            pb -> {
              seen.set(pb);
              return new FakeProcess(new byte[] {1}, "", 0, false);
            });
    Path out = tmp.resolve("pacific_aqua_2026-04-09_020000.sql.gz");
    IOException ex =
        assertThrows(
            IOException.class,
            () -> runner.dumpToGzip("  ", "h", 3306, "u", null, "db", out, ""));
    assertTrue(ex.getMessage().contains("timed out"));
    assertEquals("mysqldump", seen.get().command().get(0));
  }

  @Test
  void defaultStarterWrapsIoException() {
    MysqldumpRunner runner = new MysqldumpRunner();
    Path out = tmp.resolve("pacific_aqua_2026-04-09_020000.sql.gz");
    assertThrows(
        IOException.class,
        () ->
            runner.dumpToGzip(
                "mysqldump-binary-that-does-not-exist-xyz",
                "mysql",
                3306,
                "u",
                "p",
                "db",
                out,
                ""));
  }

  @Test
  void helpersDetectLoopbackAndMissingBinary() {
    assertTrue(MysqldumpRunner.isLoopback("127.0.0.1"));
    assertTrue(MysqldumpRunner.isLoopback("localhost"));
    assertFalse(MysqldumpRunner.isLoopback("mysql"));
    assertTrue(
        MysqldumpRunner.isMissingBinary(
            new IOException("Cannot run program \"mysqldump\": CreateProcess error=2")));
    assertFalse(MysqldumpRunner.isMissingBinary(new IOException("access denied")));
  }

  private static final class FakeProcess extends Process {
    private final ByteArrayInputStream stdout;
    private final ByteArrayInputStream stderr;
    private final int code;
    private final boolean finishes;
    private final ByteArrayOutputStream stdin = new ByteArrayOutputStream();

    FakeProcess(byte[] out, String err, int code) {
      this(out, err, code, true);
    }

    FakeProcess(byte[] out, String err, int code, boolean finishes) {
      this.stdout = new ByteArrayInputStream(out);
      this.stderr = new ByteArrayInputStream(err.getBytes(StandardCharsets.UTF_8));
      this.code = code;
      this.finishes = finishes;
    }

    @Override
    public OutputStream getOutputStream() {
      return stdin;
    }

    @Override
    public InputStream getInputStream() {
      return stdout;
    }

    @Override
    public InputStream getErrorStream() {
      return stderr;
    }

    @Override
    public int waitFor() {
      return code;
    }

    @Override
    public boolean waitFor(long timeout, java.util.concurrent.TimeUnit unit) {
      return finishes;
    }

    @Override
    public int exitValue() {
      return code;
    }

    @Override
    public void destroy() {}

    @Override
    public Process destroyForcibly() {
      return this;
    }

    @Override
    public boolean isAlive() {
      return false;
    }
  }
}
