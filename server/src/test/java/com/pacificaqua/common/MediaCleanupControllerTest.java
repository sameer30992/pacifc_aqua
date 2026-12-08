package com.pacificaqua.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MediaCleanupControllerTest {

  @Mock OrphanMediaCleanupService cleanup;
  @InjectMocks MediaCleanupController controller;

  @Test
  void cleanupOrphansDelegates() {
    OrphanMediaCleanupService.CleanupResult result = mock(OrphanMediaCleanupService.CleanupResult.class);
    when(cleanup.cleanupOrphans()).thenReturn(result);
    assertEquals(result, controller.cleanupOrphans());
  }
}