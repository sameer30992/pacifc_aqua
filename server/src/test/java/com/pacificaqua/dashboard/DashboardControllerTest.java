package com.pacificaqua.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pacificaqua.dashboard.DashboardDtos.DashboardSummary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DashboardControllerTest {

  @Mock DashboardService service;
  @InjectMocks DashboardController controller;

  @Test
  void summaryDelegates() {
    DashboardSummary summary = mock(DashboardSummary.class);
    when(service.summary("2025-06")).thenReturn(summary);
    assertEquals(summary, controller.summary("2025-06"));
  }
}