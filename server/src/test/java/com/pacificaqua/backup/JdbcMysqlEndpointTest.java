package com.pacificaqua.backup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class JdbcMysqlEndpointTest {

  @Test
  void parsesHostPortDatabase() {
    JdbcMysqlEndpoint ep =
        JdbcMysqlEndpoint.parse(
            "jdbc:mysql://mysql:3306/pacific_aqua?useSSL=false&serverTimezone=Asia/Kolkata");
    assertEquals("mysql", ep.host());
    assertEquals(3306, ep.port());
    assertEquals("pacific_aqua", ep.database());
  }

  @Test
  void defaultsPortWhenOmitted() {
    JdbcMysqlEndpoint ep = JdbcMysqlEndpoint.parse("jdbc:mysql://127.0.0.1/pacific_aqua");
    assertEquals("127.0.0.1", ep.host());
    assertEquals(3306, ep.port());
    assertEquals("pacific_aqua", ep.database());
  }

  @Test
  void stripsTrailingSlashOnDatabase() {
    JdbcMysqlEndpoint ep = JdbcMysqlEndpoint.parse("jdbc:mysql://db:3307/pacific_aqua/");
    assertEquals("db", ep.host());
    assertEquals(3307, ep.port());
    assertEquals("pacific_aqua", ep.database());
  }

  @Test
  void rejectsBlankAndNonMysql() {
    assertThrows(IllegalArgumentException.class, () -> JdbcMysqlEndpoint.parse(" "));
    assertThrows(IllegalArgumentException.class, () -> JdbcMysqlEndpoint.parse(null));
    assertThrows(
        IllegalArgumentException.class, () -> JdbcMysqlEndpoint.parse("jdbc:postgres://x/y"));
  }
}
