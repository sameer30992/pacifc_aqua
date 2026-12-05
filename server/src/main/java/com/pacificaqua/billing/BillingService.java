package com.pacificaqua.billing;

import com.pacificaqua.auth.SecurityUtils;
import com.pacificaqua.billing.BillingDtos.*;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.Invoice;
import com.pacificaqua.domain.InvoiceLine;
import com.pacificaqua.domain.Visit;
import com.pacificaqua.domain.VisitLine;
import com.pacificaqua.domain.enums.VisitStatus;
import com.pacificaqua.repo.CustomerRepository;
import com.pacificaqua.repo.InvoiceRepository;
import com.pacificaqua.repo.VisitRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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
  private static final String HSN = "2201";

  private final CustomerRepository customers;
  private final VisitRepository visits;
  private final InvoiceRepository invoices;

  @PersistenceContext
  private EntityManager em;

  public BillingService(
      CustomerRepository customers, VisitRepository visits, InvoiceRepository invoices) {
    this.customers = customers;
    this.visits = visits;
    this.invoices = invoices;
  }

  @Transactional(readOnly = true)
  public CustomerLedger ledger(Long customerId, List<Integer> years, List<Integer> months) {
    PeriodSelection sel = PeriodSelection.of(years, months);
    return buildLedger(customerId, sel, /*unbilledOnly*/ false);
  }

  /** Preview month-wise bill for selected months (unbilled P&S only). Does not consume invoice no. */
  @Transactional(readOnly = true)
  public BillPreview preview(GenerateBillRequest req) {
    return buildBill(req, false);
  }

  /** Persist invoice, mark included P&S visits billed, assign invoice no. */
  @Transactional
  public BillPreview persistBill(GenerateBillRequest req) {
    return buildBill(req, true);
  }

  /** Prefer preview / persistBill. persist=true → persistBill, else preview. */
  @Transactional
  public BillPreview generate(GenerateBillRequest req) {
    if (Boolean.TRUE.equals(req.persist())) {
      return persistBill(req);
    }
    return preview(req);
  }

  @Transactional(readOnly = true)
  public List<InvoiceSummary> listInvoices(Long customerId) {
    if (!customers.existsById(customerId)) {
      throw ApiException.notFound("Customer not found");
    }
    return invoices.findByCustomerIdOrderByInvoiceAtDesc(customerId).stream()
        .map(inv -> new InvoiceSummary(
            inv.getId(),
            inv.getInvoiceNo(),
            inv.getInvoiceAt(),
            inv.getPeriodLabel(),
            inv.getAmountTotal(),
            inv.getAmountPaid(),
            inv.getBalanceDue()))
        .toList();
  }

  @Transactional(readOnly = true)
  public BillPreview getInvoice(Long invoiceId) {
    Invoice invoice = invoices.findById(invoiceId)
        .orElseThrow(() -> ApiException.notFound("Invoice not found"));
    return toBillPreviewFromInvoice(invoice);
  }

  /**
   * Re-open the latest invoice already issued for visits in the selected months
   * (print / download again — does not create a new invoice number).
   */
  @Transactional(readOnly = true)
  public BillPreview previousBill(GenerateBillRequest req) {
    PeriodSelection sel = PeriodSelection.of(req.years(), req.months());
    List<Long> invoiceIds = invoices.findInvoiceIdsForCustomerBetween(
        req.customerId(), sel.startInclusive(), sel.endExclusive());
    if (invoiceIds == null || invoiceIds.isEmpty()) {
      throw ApiException.notFound("No previous bill for the selected months");
    }
    // Keep only invoices whose visits fall in the exact selected year×month set
    List<Visit> inRange = visits
        .findByCustomerIdAndStatusAndVisitAtGreaterThanEqualAndVisitAtLessThanOrderByVisitAtAsc(
            req.customerId(), VisitStatus.ACTIVE, sel.startInclusive(), sel.endExclusive());
    Set<Long> matchedInvoiceIds = new HashSet<>();
    for (Visit v : inRange) {
      if (v.getBilledInvoiceId() == null || !sel.matches(v)) continue;
      matchedInvoiceIds.add(v.getBilledInvoiceId());
    }
    if (matchedInvoiceIds.isEmpty()) {
      throw ApiException.notFound("No previous bill for the selected months");
    }
    Invoice latest = invoices.findByIdIn(matchedInvoiceIds).stream()
        .max((a, b) -> {
          Instant aa = a.getInvoiceAt() == null ? Instant.EPOCH : a.getInvoiceAt();
          Instant bb = b.getInvoiceAt() == null ? Instant.EPOCH : b.getInvoiceAt();
          return aa.compareTo(bb);
        })
        .orElseThrow(() -> ApiException.notFound("No previous bill for the selected months"));
    return toBillPreviewFromInvoice(latest);
  }

  private BillPreview toBillPreviewFromInvoice(Invoice invoice) {
    var customer = customers.findById(invoice.getCustomerId())
        .orElseThrow(() -> ApiException.notFound("Customer not found"));
    List<Integer> years = parseIntList(invoice.getYearsJson());
    List<Integer> months = parseIntList(invoice.getMonthsJson());
    List<BillLine> productLines = invoice.getLines().stream()
        .map(l -> new BillLine(
            l.getLineNo() == null ? 0 : l.getLineNo(),
            l.getHsn() == null ? HSN : l.getHsn(),
            l.getDescription(),
            l.getQty() == null ? 0 : l.getQty(),
            l.getRate() == null ? BigDecimal.ZERO : l.getRate(),
            l.getAmount() == null ? BigDecimal.ZERO : l.getAmount()))
        .toList();
    CustomerLedger ledger = new CustomerLedger(
        customer.getId(),
        customer.getName(),
        customer.getPhone(),
        customer.getCityArea(),
        customer.getCardNo(),
        visits.sumBalanceByCustomer(customer.getId()),
        invoice.getPreviousBalance() == null ? BigDecimal.ZERO : invoice.getPreviousBalance(),
        years,
        months,
        List.of(),
        invoice.getAmountTotal() == null ? BigDecimal.ZERO : invoice.getAmountTotal(),
        invoice.getAmountPaid() == null ? BigDecimal.ZERO : invoice.getAmountPaid(),
        invoice.getBalanceDue() == null ? BigDecimal.ZERO : invoice.getBalanceDue(),
        0);
    String words = invoice.getAmountInWords() == null || invoice.getAmountInWords().isBlank()
        ? amountInWords(invoice.getAmountTotal())
        : invoice.getAmountInWords();
    String period = invoice.getPeriodLabel() == null || invoice.getPeriodLabel().isBlank()
        ? periodLabel(PeriodSelection.of(years, months))
        : invoice.getPeriodLabel();
    return new BillPreview(invoice.getInvoiceNo(), true, period, ledger, productLines, words);
  }

  private static List<Integer> parseIntList(String raw) {
    if (raw == null || raw.isBlank()) return List.of();
    String s = raw.trim();
    if (s.startsWith("[") && s.endsWith("]")) {
      s = s.substring(1, s.length() - 1);
    }
    if (s.isBlank()) return List.of();
    List<Integer> out = new ArrayList<>();
    for (String part : s.split(",")) {
      String p = part.trim();
      if (p.isEmpty()) continue;
      try {
        out.add(Integer.parseInt(p));
      } catch (NumberFormatException ignored) {
        // skip bad token
      }
    }
    return out;
  }

  private BillPreview buildBill(GenerateBillRequest req, boolean persist) {
    PeriodSelection sel = PeriodSelection.of(req.years(), req.months());
    CustomerLedger billable = buildLedger(req.customerId(), sel, /*unbilledOnly*/ true);
    String periodLabel = periodLabel(sel);
    List<BillLine> productLines = aggregateProductLines(billable);

    if (persist) {
      if (billable.lines().isEmpty()) {
        throw ApiException.badRequest(
            "No unbilled P&S entries in the selected months. Already billed rows are skipped.");
      }
      String billNo = nextInvoiceNo();
      Invoice invoice = saveInvoice(billNo, periodLabel, sel, billable, productLines);
      markVisitsBilled(billable.lines(), invoice.getId());
      BigDecimal wordsBase = wordsBase(billable);
      return new BillPreview(
          billNo, true, periodLabel, billable, productLines, amountInWords(wordsBase));
    }

    BigDecimal wordsBase = wordsBase(billable);
    return new BillPreview(
        "DRAFT", false, periodLabel, billable, productLines, amountInWords(wordsBase));
  }

  private Invoice saveInvoice(
      String billNo,
      String periodLabel,
      PeriodSelection sel,
      CustomerLedger billable,
      List<BillLine> productLines) {
    BigDecimal previous = billable.previousBalance() == null ? BigDecimal.ZERO : billable.previousBalance();
    BigDecimal total = billable.totalAmount() == null ? BigDecimal.ZERO : billable.totalAmount();
    BigDecimal paid = billable.totalPaid() == null ? BigDecimal.ZERO : billable.totalPaid();
    BigDecimal due = previous.add(total).subtract(paid).max(BigDecimal.ZERO);

    Invoice invoice = new Invoice();
    invoice.setInvoiceNo(billNo);
    invoice.setCustomerId(billable.customerId());
    invoice.setInvoiceAt(Instant.now());
    invoice.setPeriodLabel(periodLabel);
    invoice.setYearsJson(sel.yearsList().toString());
    invoice.setMonthsJson(sel.monthsList().toString());
    invoice.setPreviousBalance(previous);
    invoice.setAmountTotal(total);
    invoice.setAmountPaid(paid);
    invoice.setBalanceDue(due);
    invoice.setAmountInWords(amountInWords(wordsBase(billable)));
    invoice.setCreatedBy(SecurityUtils.requireUser().getId());

    int nos = 1;
    for (BillLine row : productLines) {
      InvoiceLine line = new InvoiceLine();
      line.setLineNo(nos++);
      line.setHsn(row.hsn());
      line.setDescription(row.description());
      line.setQty(row.qty());
      line.setRate(row.rate());
      line.setAmount(row.amount());
      invoice.addLine(line);
    }
    return invoices.save(invoice);
  }

  private void markVisitsBilled(List<LedgerLine> lines, Long invoiceId) {
    Set<Long> ids = new HashSet<>();
    for (LedgerLine line : lines) {
      if (line.visitId() != null) ids.add(line.visitId());
    }
    if (ids.isEmpty()) return;
    for (Visit visit : visits.findAllById(ids)) {
      if (visit.getStatus() != VisitStatus.ACTIVE) continue;
      if (visit.getBilledInvoiceId() != null) continue;
      visit.setBilledInvoiceId(invoiceId);
      visit.setUpdatedBy(SecurityUtils.requireUser().getId());
    }
  }

  private String nextInvoiceNo() {
    String fy = financialYearLabel(java.time.LocalDate.now(ZONE));
    String seqKey = "FY" + fy; // e.g. FY25-26 · CHAR(7)
    em.createNativeQuery("""
        INSERT INTO bill_sequences (ym, last_seq) VALUES (?1, 1)
        ON DUPLICATE KEY UPDATE last_seq = last_seq + 1
        """)
        .setParameter(1, seqKey)
        .executeUpdate();
    Number seq = (Number) em.createNativeQuery("SELECT last_seq FROM bill_sequences WHERE ym = ?1")
        .setParameter(1, seqKey)
        .getSingleResult();
    return "PA/" + fy + "/" + String.format("%04d", seq.intValue());
  }

  /** e.g. 05 Dec 2025 → 25-26 (FY starts 1 Apr). */
  static String financialYearLabel(java.time.LocalDate date) {
    int startYear = date.getMonthValue() >= 4 ? date.getYear() : date.getYear() - 1;
    return String.format("%02d-%02d", startYear % 100, (startYear + 1) % 100);
  }

  private CustomerLedger buildLedger(Long customerId, PeriodSelection sel, boolean unbilledOnly) {
    var customer = customers.findById(customerId).orElseThrow(() -> ApiException.notFound("Customer not found"));

    Instant rangeStart = sel.startInclusive();
    Instant rangeEnd = sel.endExclusive();
    BigDecimal previousBalance = visits.sumBalanceByCustomerBefore(customerId, rangeStart);
    if (previousBalance == null) previousBalance = BigDecimal.ZERO;

    List<Visit> inRange = visits
        .findByCustomerIdAndStatusAndVisitAtGreaterThanEqualAndVisitAtLessThanOrderByVisitAtAsc(
            customerId, VisitStatus.ACTIVE, rangeStart, rangeEnd);

    List<Visit> matched = inRange.stream().filter(sel::matches).toList();
    if (unbilledOnly) {
      matched = matched.stream().filter(v -> v.getBilledInvoiceId() == null).toList();
    }

    Map<Long, String> invoiceNos = loadInvoiceNos(matched);

    BigDecimal totalAmount = BigDecimal.ZERO;
    BigDecimal totalPaid = BigDecimal.ZERO;
    BigDecimal totalBalance = BigDecimal.ZERO;
    int unbilledCount = 0;
    List<LedgerLine> lines = new ArrayList<>(matched.size());
    for (Visit v : matched) {
      Map<String, Integer> given = new LinkedHashMap<>();
      for (var line : v.getLines()) {
        given.merge(line.getProductNameSnap(), line.getQtyDiya(), Integer::sum);
      }
      boolean billed = v.getBilledInvoiceId() != null;
      if (!billed) unbilledCount++;
      lines.add(new LedgerLine(
          v.getId(),
          v.getVisitNo(),
          v.getVisitAt(),
          given,
          v.getAmountTotal(),
          v.getAmountPaid(),
          v.getBalance(),
          billed,
          v.getBilledInvoiceId(),
          billed ? invoiceNos.get(v.getBilledInvoiceId()) : null));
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
        totalBalance,
        unbilledCount);
  }

  private Map<Long, String> loadInvoiceNos(List<Visit> visitsList) {
    Set<Long> ids = new HashSet<>();
    for (Visit v : visitsList) {
      if (v.getBilledInvoiceId() != null) ids.add(v.getBilledInvoiceId());
    }
    if (ids.isEmpty()) return Map.of();
    Map<Long, String> map = new HashMap<>();
    for (Invoice inv : invoices.findByIdIn(ids)) {
      map.put(inv.getId(), inv.getInvoiceNo());
    }
    return map;
  }

  /**
   * Aggregate Given qty by product using rate snaps from visit lines (prefer last seen rate).
   */
  private List<BillLine> aggregateProductLines(CustomerLedger billable) {
    if (billable.lines().isEmpty()) return List.of();

    Set<Long> visitIds = billable.lines().stream()
        .map(LedgerLine::visitId)
        .filter(id -> id != null)
        .collect(Collectors.toCollection(LinkedHashSet::new));
    if (visitIds.isEmpty()) return List.of();

    Map<String, Agg> byName = new LinkedHashMap<>();
    for (Visit v : visits.findAllById(visitIds)) {
      for (VisitLine line : v.getLines()) {
        int qty = line.getQtyDiya() == null ? 0 : line.getQtyDiya();
        if (qty <= 0) continue;
        String name = line.getProductNameSnap();
        BigDecimal rate = line.getRateSnap() == null ? BigDecimal.ZERO : line.getRateSnap();
        Agg agg = byName.get(name);
        if (agg == null) {
          agg = new Agg(name, rate);
          byName.put(name, agg);
        }
        agg.qty += qty;
        agg.rate = rate;
        agg.amount = agg.amount.add(rate.multiply(BigDecimal.valueOf(qty)));
      }
    }

    List<BillLine> out = new ArrayList<>();
    int nos = 1;
    for (Agg agg : byName.values()) {
      out.add(new BillLine(
          nos++,
          HSN,
          agg.name,
          agg.qty,
          agg.rate.setScale(2, RoundingMode.HALF_UP),
          agg.amount.setScale(2, RoundingMode.HALF_UP)));
    }
    return out;
  }

  private static BigDecimal wordsBase(CustomerLedger ledger) {
    if (ledger.totalAmount() != null && ledger.totalAmount().compareTo(BigDecimal.ZERO) > 0) {
      return ledger.totalAmount();
    }
    BigDecimal prev = ledger.previousBalance() == null ? BigDecimal.ZERO : ledger.previousBalance();
    BigDecimal bal = ledger.totalBalance() == null ? BigDecimal.ZERO : ledger.totalBalance();
    return prev.add(bal).max(BigDecimal.ZERO);
  }

  private static String amountInWords(BigDecimal amount) {
    long rupees = amount == null ? 0 : amount.longValue();
    return "Rupees " + rupees + " only";
  }

  private static String periodLabel(PeriodSelection sel) {
    List<YearMonth> yms = new ArrayList<>();
    for (int y : sel.yearsList()) {
      for (int m : sel.monthsList()) {
        yms.add(YearMonth.of(y, m));
      }
    }
    yms.sort(YearMonth::compareTo);
    if (yms.isEmpty()) return "—";
    if (yms.size() == 1) {
      YearMonth ym = yms.get(0);
      return ym.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + ym.getYear();
    }
    YearMonth first = yms.get(0);
    YearMonth last = yms.get(yms.size() - 1);
    String a = first.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + first.getYear();
    String b = last.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + last.getYear();
    return a + " – " + b + " (" + yms.size() + " months)";
  }

  private static final class Agg {
    final String name;
    int qty;
    BigDecimal rate;
    BigDecimal amount = BigDecimal.ZERO;

    Agg(String name, BigDecimal rate) {
      this.name = name;
      this.rate = rate == null ? BigDecimal.ZERO : rate;
    }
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

    List<Integer> yearsList() {
      return years.stream().sorted().toList();
    }

    List<Integer> monthsList() {
      return months.stream().sorted().toList();
    }
  }
}
