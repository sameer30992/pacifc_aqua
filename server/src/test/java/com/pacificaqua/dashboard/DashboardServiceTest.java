package com.pacificaqua.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.pacificaqua.domain.enums.PaymentStatus;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.repo.VisitRepository;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DashboardServiceTest {

  @Mock VisitRepository visits;
  @Mock UserRepository users;

  @InjectMocks DashboardService service;

  @Test
  void summaryBuildsKpisAndWeekBars() {
    when(visits.dashboardKpis(any(), any()))
        .thenReturn(List.<Object[]>of(new Object[] {
            BigDecimal.valueOf(100),
            BigDecimal.valueOf(80),
            BigDecimal.TEN,
            2L
        }));
    when(users.countByRoleAndStatus(UserRole.HELPER, UserStatus.ACTIVE)).thenReturn(4L);

    when(visits.findRecentSalesEnriched())
        .thenReturn(List.<Object[]>of(new Object[] {
            1L, "PA-1", 10L, "Cust", null, 20L, "Helper", null, BigDecimal.valueOf(50), "PAID"
        }));

    LocalDate monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY);
    when(visits.sumRevenueByDay(any(), any()))
        .thenReturn(List.<Object[]>of(new Object[] {Date.valueOf(monday), BigDecimal.ONE}));
    when(visits.sumRevenueByPaymentStatus(any(), any()))
        .thenReturn(List.<Object[]>of(new Object[] {PaymentStatus.PAID, BigDecimal.ONE}));
    when(visits.sumRevenueByProduct(any(), any()))
        .thenReturn(List.<Object[]>of(new Object[] {"Jar 20L", BigDecimal.valueOf(99)}));

    var summary = service.summary("2026-01");
    assertNotNull(summary.kpis());
    assertEquals(BigDecimal.valueOf(100), summary.kpis().revenue());
    assertEquals(4L, summary.kpis().staffPresent());
    assertEquals(1, summary.recentSales().size());
    assertEquals("Cust", summary.recentSales().get(0).customerName());

    // Cache hit should return same instance within TTL
    assertEquals(summary, service.summary("2026-01"));
  }
}
