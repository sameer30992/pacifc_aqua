package com.pacificaqua.dashboard;

import com.pacificaqua.dashboard.DashboardDtos.*;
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
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {
  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

  private final VisitRepository visits;
  private final UserRepository users;
  private final CustomerRepository customers;

  public DashboardService(VisitRepository visits, UserRepository users, CustomerRepository customers) {
    this.visits = visits;
    this.users = users;
    this.customers = customers;
  }

  @Transactional(readOnly = true)
  public DashboardSummary summary(String month) {
    LocalDate first = month != null && month.matches("\\d{4}-\\d{2}")
        ? LocalDate.parse(month + "-01")
        : LocalDate.now(ZONE).withDayOfMonth(1);
    var from = first.atStartOfDay(ZONE).toInstant();
    var to = first.plusMonths(1).atStartOfDay(ZONE).toInstant();

    BigDecimal revenue = visits.sumRevenue(from, to);
    BigDecimal collected = visits.sumCollected(from, to);
    BigDecimal pending = visits.sumAllPending();
    long visitCount = visits.countByStatusAndVisitAtGreaterThanEqualAndVisitAtLessThan(VisitStatus.ACTIVE, from, to);
    long staff = users.countByRoleAndStatus(UserRole.HELPER, UserStatus.ACTIVE);

    List<Visit> recent = visits.findTop8ByStatusOrderByVisitAtDesc(VisitStatus.ACTIVE);
    Set<Long> customerIds = new HashSet<>();
    Set<Long> helperIds = new HashSet<>();
    for (Visit v : recent) {
      if (v.getCustomerId() != null) customerIds.add(v.getCustomerId());
      if (v.getHelperId() != null) helperIds.add(v.getHelperId());
    }
    Map<Long, Customer> customerById = new HashMap<>();
    for (Customer c : customers.findAllById(customerIds)) customerById.put(c.getId(), c);
    Map<Long, User> helperById = new HashMap<>();
    for (User u : users.findAllById(helperIds)) helperById.put(u.getId(), u);

    List<RecentSale> enriched = new ArrayList<>(recent.size());
    for (Visit v : recent) {
      Customer customer = customerById.get(v.getCustomerId());
      User helper = v.getHelperId() == null ? null : helperById.get(v.getHelperId());
      enriched.add(new RecentSale(
          v.getId(),
          v.getVisitNo(),
          v.getCustomerId(),
          customer != null ? customer.getName() : "Customer",
          customer != null ? customer.getAvatarPath() : null,
          v.getHelperId(),
          helper != null ? helper.getName() : "—",
          helper != null ? helper.getAvatarPath() : null,
          v.getAmountTotal(),
          v.getPaymentStatus().name()));
    }

    LocalDate today = LocalDate.now(ZONE);
    LocalDate weekStart = today.with(DayOfWeek.MONDAY);
    var weekFrom = weekStart.atStartOfDay(ZONE).toInstant();
    var weekTo = weekStart.plusDays(7).atStartOfDay(ZONE).toInstant();
    Map<LocalDate, BigDecimal> revenueByDay = new HashMap<>();
    for (Object[] row : visits.sumRevenueByDay(weekFrom, weekTo)) {
      LocalDate day = toLocalDate(row[0]);
      if (day != null) {
        revenueByDay.put(day, row[1] == null ? BigDecimal.ZERO : (BigDecimal) row[1]);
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
      BigDecimal amt = row[1] == null ? BigDecimal.ZERO : (BigDecimal) row[1];
      payMix.put(status.name(), amt);
    }

    Map<String, BigDecimal> prodMix = new HashMap<>();
    for (Object[] row : visits.sumRevenueByProduct(from, to)) {
      String name = row[0] == null ? "—" : String.valueOf(row[0]);
      BigDecimal amt = row[1] == null ? BigDecimal.ZERO : (BigDecimal) row[1];
      prodMix.merge(name, amt, BigDecimal::add);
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
