package com.pacificaqua.backup;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses Spring JDBC MySQL URLs into host / port / database. */
final class JdbcMysqlEndpoint {
  private static final Pattern JDBC =
      Pattern.compile("^jdbc:mysql://([^:/?]+)(?::(\\d+))?/([^?]+)");

  private final String host;
  private final int port;
  private final String database;

  private JdbcMysqlEndpoint(String host, int port, String database) {
    this.host = host;
    this.port = port;
    this.database = database;
  }

  static JdbcMysqlEndpoint parse(String jdbcUrl) {
    if (jdbcUrl == null || jdbcUrl.isBlank()) {
      throw new IllegalArgumentException("Datasource URL is blank");
    }
    Matcher m = JDBC.matcher(jdbcUrl.trim());
    if (!m.find()) {
      throw new IllegalArgumentException("Unsupported datasource URL (expected jdbc:mysql://…)");
    }
    String host = m.group(1);
    int port = m.group(2) == null ? 3306 : Integer.parseInt(m.group(2));
    String database = m.group(3);
    if (database.endsWith("/")) {
      database = database.substring(0, database.length() - 1);
    }
    return new JdbcMysqlEndpoint(host, port, database);
  }

  String host() {
    return host;
  }

  int port() {
    return port;
  }

  String database() {
    return database;
  }
}
