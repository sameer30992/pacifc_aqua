package com.pacificaqua.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.pacificaqua.domain.Customer;
import com.pacificaqua.domain.User;
import com.pacificaqua.domain.Visit;
import com.pacificaqua.domain.enums.PaymentStatus;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.domain.enums.VisitStatus;
import com.pacificaqua.repo.CustomerRepository;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.repo.VisitRepository;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.Instant;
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
  @Mock CustomerRepository customers;

  @InjectMocks DashboardService service;

  @Test
  void summaryBuildsKpisAndWeekBars() {
    when(visits.sumRevenue(any(), any())).thenReturn(BigDecimal.valueOf(100));
    when(visits.sumCollected(any(), any())).thenReturn(BigDecimal.valueOf(80));
    when(visits.sumAllPending()).thenReturn(BigDecimal.TEN);
    when(visits.countByStatusAndVisitAtGreaterThanEqualAndVisitAtLessThan(
            eq(VisitStatus.ACTIVE), any(), any()))
        .thenReturn(2L);
    when(users.countByRoleAndStatus(UserRole.HELPER, UserStatus.ACTIVE)).thenReturn(4L);

    Visit v = new Visit();
    v.setId(1L);
    v.setVisitNo("PA-1");
    v.setCustomerId(10L);
    v.setHelperId(20L);
    v.setAmountTotal(BigDecimal.valueOf(50));
    v.setPaymentStatus(PaymentStatus.PAID);
    v.setVisitAt(Instant.now());
    when(visits.findTop8ByStatusOrderByVisitAtDesc(VisitStatus.ACTIVE)).thenReturn(List.of(v));

    Customer c = new Customer();
    c.setId(10L);
    c.setName("Cust");
    when(customers.findAllById(any())).thenReturn(List.of(c));
    User h = new User();
    h.setId(20L);
    h.setName("Helper");
    when(users.findAllById(any())).thenReturn(List.of(h));

    LocalDate monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY);
    when(visits.sumRevenueByDay(any(), any()))
        .thenReturn(List.<Object[]>of(new Object[] {Date.valueOf(monday), BigDecimal.ONE}));
    when(visits.sumRevenueByPaymentStatus(any(), any()))
        .thenReturn(List.<Object[]>of(new Object[] {PaymentStatus.PAID, BigDecimal.ONE}));
    when(visits.sumRevenueByProduct(any(), any()))
        .thenReturn(List.<Object[]>of(new Object[] {"Jar 20L", BigDecimal.valueOf(99)}));

    var summary = service.summary("2026-01");
    assertNotNull(summary.kpis());
    assertEquals(7, summary.salesThisWeek().size());
    assertEquals(1, summary.recentSales().size());
    assertEquals("Jar 20L", summary.kpis().topProduct());
  }
}