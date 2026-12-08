package com.pacificaqua.backup;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class BackupScheduler {
  private final BackupService backups;

  public BackupScheduler(BackupService backups) {
    this.backups = backups;
  }

  /** Daily dump at 02:00 Asia/Kolkata (override via app.backup.cron). */
  @Scheduled(cron = "${app.backup.cron:0 0 2 * * *}", zone = "Asia/Kolkata")
  public void scheduledBackup() {
    backups.runScheduledBackup();
  }
}
