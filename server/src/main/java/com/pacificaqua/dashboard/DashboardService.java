package com.pacificaqua.dashboard;

import com.pacificaqua.dashboard.DashboardDtos.*;
import com.pacificaqua.domain.enums.PaymentStatus;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.repo.VisitRepository;
import java.math.BigDecimal;
import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {
  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
  private static final long CACHE_TTL_MS = 45_000L;

  private final VisitRepository visits;
  private final UserRepository users;

  private final Object cacheLock = new Object();
  private volatile String cachedMonthKey;
  private volatile long cachedAtMs;
  private volatile DashboardSummary cachedSummary;

  public DashboardService(VisitRepository visits, UserRepository users) {
    this.visits = visits;
    this.users = users;
  }

  @Transactional(readOnly = true)
  public DashboardSummary summary(String month) {
    String key = month == null ? "" : month.trim();
    long now = System.currentTimeMillis();
    DashboardSummary hit = cachedSummary;
    if (hit != null && key.equals(cachedMonthKey) && now - cachedAtMs < CACHE_TTL_MS) {
      return hit;
    }
    synchronized (cacheLock) {
      now = System.currentTimeMillis();
      hit = cachedSummary;
      if (hit != null && key.equals(cachedMonthKey) && now - cachedAtMs < CACHE_TTL_MS) {
        return hit;
      }
      DashboardSummary built = buildSummary(key.isEmpty() ? null : key);
      cachedSummary = built;
      cachedMonthKey = key;
      cachedAtMs = now;
      return built;
    }
  }

  private DashboardSummary buildSummary(String month) {
    LocalDate first = month != null && month.matches("\\d{4}-\\d{2}")
        ? LocalDate.parse(month + "-01")
        : LocalDate.now(ZONE).withDayOfMonth(1);
    var from = first.atStartOfDay(ZONE).toInstant();
    var to = first.plusMonths(1).atStartOfDay(ZONE).toInstant();

    BigDecimal revenue = BigDecimal.ZERO;
    BigDecimal collected = BigDecimal.ZERO;
    BigDecimal pending = BigDecimal.ZERO;
    long visitCount = 0L;
    List<Object[]> kpiRows = visits.dashboardKpis(from, to);
    if (kpiRows != null && !kpiRows.isEmpty() && kpiRows.get(0) != null) {
      Object[] kpi = kpiRows.get(0);
      revenue = toBd(kpi[0]);
      collected = toBd(kpi[1]);
      pending = toBd(kpi[2]);
      visitCount = toLong(kpi[3]);
    }
    long staff = users.countByRoleAndStatus(UserRole.HELPER, UserStatus.ACTIVE);

    List<RecentSale> enriched = new ArrayList<>();
    for (Object[] row : visits.findRecentSalesEnriched()) {
      Long helperId = row[5] == null ? null : ((Number) row[5]).longValue();
      enriched.add(new RecentSale(
          ((Number) row[0]).longValue(),
          String.valueOf(row[1]),
          ((Number) row[2]).longValue(),
          row[3] == null ? "Customer" : String.valueOf(row[3]),
          row[4] == null ? null : String.valueOf(row[4]),
          helperId,
          row[6] == null ? "—" : String.valueOf(row[6]),
          row[7] == null ? null : String.valueOf(row[7]),
          toBd(row[8]),
          row[9] == null ? PaymentStatus.PENDING.name() : String.valueOf(row[9])));
    }

    LocalDate today = LocalDate.now(ZONE);
    LocalDate weekStart = today.with(DayOfWeek.MONDAY);
    var weekFrom = weekStart.atStartOfDay(ZONE).toInstant();
    var weekTo = weekStart.plusDays(7).atStartOfDay(ZONE).toInstant();
    Map<LocalDate, BigDecimal> revenueByDay = new HashMap<>();
    for (Object[] row : visits.sumRevenueByDay(weekFrom, weekTo)) {
      LocalDate day = toLocalDate(row[0]);
      if (day != null) {
        revenueByDay.put(day, toBd(row[1]));
      }
    }
    List<WeekBar> week = new ArrayList<>(7);
    for (int i = 0; i < 7; i++) {
      LocalDate d = weekStart.plusDays(i);
      week.add(new WeekBar(
          d.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
          revenueByDay.getOrDefault(d, BigDecimal.ZERO)));
    }

    Map<String, BigDecimal> payMix = new HashMap<>();
    for (Object[] row : visits.sumRevenueByPaymentStatus(from, to)) {
      PaymentStatus status = (PaymentStatus) row[0];
      payMix.put(status.name(), toBd(row[1]));
    }

    Map<String, BigDecimal> prodMix = new HashMap<>();
    for (Object[] row : visits.sumRevenueByProduct(from, to)) {
      String name = row[0] == null ? "—" : String.valueOf(row[0]);
      prodMix.merge(name, toBd(row[1]), BigDecimal::add);
    }

    String topProduct = prodMix.entrySet().stream()
        .max(Map.Entry.comparingByValue())
        .map(Map.Entry::getKey)
        .orElse("—");

    KpiBlock kpis = new KpiBlock(revenue, collected, pending, visitCount, topProduct, staff);
    List<NamedValue> paymentMix = payMix.entrySet().stream()
        .map(e -> new NamedValue(e.getKey(), e.getValue())).toList();
    List<NamedValue> productMix = prodMix.entrySet().stream()
        .map(e -> new NamedValue(e.getKey(), e.getValue())).toList();

    return new DashboardSummary(kpis, week, paymentMix, productMix, enriched);
  }

  private static BigDecimal toBd(Object value) {
    if (value == null) return BigDecimal.ZERO;
    if (value instanceof BigDecimal bd) return bd;
    return new BigDecimal(value.toString());
  }

  private static long toLong(Object value) {
    if (value == null) return 0L;
    if (value instanceof Number n) return n.longValue();
    return Long.parseLong(value.toString());
  }

  private static LocalDate toLocalDate(Object value) {
    if (value == null) return null;
    if (value instanceof LocalDate ld) return ld;
    if (value instanceof Date d) return d.toLocalDate();
    if (value instanceof java.util.Date d) {
      return d.toInstant().atZone(ZONE).toLocalDate();
    }
    return LocalDate.parse(String.valueOf(value));
  }
}
