package com.pacificaqua.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AppPropertiesBackupTest {

  @Test
  void backupDefaultsAndSetters() {
    AppProperties props = new AppProperties();
    AppProperties.Backup backup = props.getBackup();
    assertEquals("./data/backups", backup.getDir());
    assertEquals(3, backup.getRetainCount());
    assertEquals("0 0 2 * * *", backup.getCron());
    assertTrue(backup.isEnabled());
    assertEquals("mysqldump", backup.getMysqldumpPath());

    backup.setDir("/app/data/backups");
    backup.setRetainCount(5);
    backup.setCron("0 30 3 * * *");
    backup.setEnabled(false);
    backup.setMysqldumpPath("/usr/bin/mysqldump");
    backup.setDockerContainer("pacific-aqua-mysql-local");

    assertEquals("/app/data/backups", backup.getDir());
    assertEquals(5, backup.getRetainCount());
    assertEquals("0 30 3 * * *", backup.getCron());
    assertFalse(backup.isEnabled());
    assertEquals("/usr/bin/mysqldump", backup.getMysqldumpPath());
    assertEquals("pacific-aqua-mysql-local", backup.getDockerContainer());
  }
}
