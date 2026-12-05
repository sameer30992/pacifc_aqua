package com.pacificaqua.billing;

import com.pacificaqua.billing.BillingDtos.*;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.Visit;
import com.pacificaqua.domain.enums.VisitStatus;
import com.pacificaqua.repo.CustomerRepository;
import com.pacificaqua.repo.VisitRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BillingService {
  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

  private final CustomerRepository customers;
  private final VisitRepository visits;

  @PersistenceContext
  private EntityManager em;

  public BillingService(CustomerRepository customers, VisitRepository visits) {
    this.customers = customers;
    this.visits = visits;
  }

  @Transactional(readOnly = true)
  public CustomerLedger ledger(Long customerId, List<Integer> years, List<Integer> months) {
    PeriodSelection sel = PeriodSelection.of(years, months);
    return buildLedger(customerId, sel, false);
  }

  @Transactional
  public BillPreview generate(GenerateBillRequest req) {
    PeriodSelection sel = PeriodSelection.of(req.years(), req.months());
    boolean cumulative = req.cumulative() == null || Boolean.TRUE.equals(req.cumulative());
    CustomerLedger ledger = buildLedger(req.customerId(), sel, cumulative);

    YearMonth through = sel.latest();
    String ym = String.format("%04d-%02d", through.getYear(), through.getMonthValue());
    em.createNativeQuery("""
        INSERT INTO bill_sequences (ym, last_seq) VALUES (?1, 1)
        ON DUPLICATE KEY UPDATE last_seq = last_seq + 1
        """)
        .setParameter(1, ym)
        .executeUpdate();
    Number seq = (Number) em.createNativeQuery("SELECT last_seq FROM bill_sequences WHERE ym = ?1")
        .setParameter(1, ym)
        .getSingleResult();
    String mon = through
        .getMonth()
        .getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
        .toUpperCase(Locale.ENGLISH);
    String billNo = mon + "/" + String.format("%03d", seq.intValue());
    // Words for amount due after previous + period net, prefer invoice gross when products exist
    BigDecimal wordsBase = ledger.totalAmount().compareTo(BigDecimal.ZERO) > 0
        ? ledger.totalAmount()
        : ledger.totalBalance().add(ledger.previousBalance()).max(BigDecimal.ZERO);
    return new BillPreview(billNo, ledger, amountInWords(wordsBase));
  }

  private CustomerLedger buildLedger(Long customerId, PeriodSelection sel, boolean cumulative) {
    var customer = customers.findById(customerId).orElseThrow(() -> ApiException.notFound("Customer not found"));

    Instant rangeStart;
    Instant rangeEnd;
    BigDecimal previousBalance;

    if (cumulative) {
      // All visits from the beginning through the end of the latest selected month
      rangeStart = Instant.EPOCH;
      rangeEnd = sel.endExclusive();
      previousBalance = BigDecimal.ZERO;
    } else {
      rangeStart = sel.startInclusive();
      rangeEnd = sel.endExclusive();
      previousBalance = visits.sumBalanceByCustomerBefore(customerId, rangeStart);
      if (previousBalance == null) previousBalance = BigDecimal.ZERO;
    }

    List<Visit> inRange = visits
        .findByCustomerIdAndStatusAndVisitAtGreaterThanEqualAndVisitAtLessThanOrderByVisitAtAsc(
            customerId, VisitStatus.ACTIVE, rangeStart, rangeEnd);

    List<Visit> list;
    if (cumulative) {
      list = inRange;
    } else {
      list = inRange.stream().filter(sel::matches).toList();
    }

    BigDecimal totalAmount = BigDecimal.ZERO;
    BigDecimal totalPaid = BigDecimal.ZERO;
    BigDecimal totalBalance = BigDecimal.ZERO;
    List<LedgerLine> lines = new ArrayList<>(list.size());
    for (Visit v : list) {
      Map<String, Integer> given = new LinkedHashMap<>();
      for (var line : v.getLines()) {
        given.merge(line.getProductNameSnap(), line.getQtyDiya(), Integer::sum);
      }
      lines.add(new LedgerLine(
          v.getId(), v.getVisitNo(), v.getVisitAt(), given,
          v.getAmountTotal(), v.getAmountPaid(), v.getBalance()));
      totalAmount = totalAmount.add(v.getAmountTotal());
      totalPaid = totalPaid.add(v.getAmountPaid());
      totalBalance = totalBalance.add(v.getBalance());
    }

    return new CustomerLedger(
        customer.getId(),
        customer.getName(),
        customer.getPhone(),
        customer.getCityArea(),
        customer.getCardNo(),
        visits.sumBalanceByCustomer(customerId),
        previousBalance,
        sel.yearsList(),
        sel.monthsList(),
        lines,
        totalAmount,
        totalPaid,
        totalBalance);
  }

  private static String amountInWords(BigDecimal amount) {
    long rupees = amount == null ? 0 : amount.longValue();
    return "Rupees " + rupees + " only";
  }

  /** Selected year×month set with range helpers. */
  private static final class PeriodSelection {
    private final Set<Integer> years;
    private final Set<Integer> months;
    private final YearMonth earliest;
    private final YearMonth latest;

    private PeriodSelection(Set<Integer> years, Set<Integer> months, YearMonth earliest, YearMonth latest) {
      this.years = years;
      this.months = months;
      this.earliest = earliest;
      this.latest = latest;
    }

    static PeriodSelection of(List<Integer> yearsIn, List<Integer> monthsIn) {
      Set<Integer> years = normalizeYears(yearsIn);
      Set<Integer> months = normalizeMonths(monthsIn);
      if (years.isEmpty() || months.isEmpty()) {
        throw ApiException.badRequest("Select at least one month and year");
      }
      YearMonth earliest = null;
      YearMonth latest = null;
      for (int y : years) {
        for (int m : months) {
          YearMonth ym = YearMonth.of(y, m);
          if (earliest == null || ym.isBefore(earliest)) earliest = ym;
          if (latest == null || ym.isAfter(latest)) latest = ym;
        }
      }
      return new PeriodSelection(years, months, earliest, latest);
    }

    private static Set<Integer> normalizeYears(List<Integer> yearsIn) {
      if (yearsIn == null || yearsIn.isEmpty()) return Set.of();
      return yearsIn.stream()
          .filter(y -> y != null && y >= 2000 && y <= 2100)
          .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static Set<Integer> normalizeMonths(List<Integer> monthsIn) {
      if (monthsIn == null || monthsIn.isEmpty()) return Set.of();
      return monthsIn.stream()
          .filter(m -> m != null && m >= 1 && m <= 12)
          .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    boolean matches(Visit v) {
      var zdt = v.getVisitAt().atZone(ZONE);
      return years.contains(zdt.getYear()) && months.contains(zdt.getMonthValue());
    }

    Instant startInclusive() {
      return earliest.atDay(1).atStartOfDay(ZONE).toInstant();
    }

    Instant endExclusive() {
      return latest.plusMonths(1).atDay(1).atStartOfDay(ZONE).toInstant();
    }

    YearMonth latest() {
      return latest;
    }

    List<Integer> yearsList() {
      return years.stream().sorted().toList();
    }

    List<Integer> monthsList() {
      return months.stream().sorted().toList();
    }
  }
}
