package com.pacificaqua.backup;

import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BackupSchedulerTest {

  @Mock BackupService backups;
  @InjectMocks BackupScheduler scheduler;

  @Test
  void scheduledBackupDelegates() {
    scheduler.scheduledBackup();
    verify(backups).runScheduledBackup();
  }
}
