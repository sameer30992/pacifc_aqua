package com.pacificaqua.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.pacificaqua.billing.BillingDtos.GenerateBillRequest;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.Customer;
import com.pacificaqua.domain.Invoice;
import com.pacificaqua.domain.Visit;
import com.pacificaqua.domain.VisitLine;
import com.pacificaqua.domain.enums.VisitStatus;
import com.pacificaqua.repo.CustomerRepository;
import com.pacificaqua.repo.InvoiceRepository;
import com.pacificaqua.repo.VisitRepository;
import com.pacificaqua.test.SecurityTestSupport;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BillingServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

  @Mock CustomerRepository customers;
  @Mock VisitRepository visits;
  @Mock InvoiceRepository invoices;
  @Mock EntityManager em;
  @Mock Query insertSeq;
  @Mock Query selectSeq;

  @InjectMocks BillingService service;

  @BeforeEach
  void setup() {
    ReflectionTestUtils.setField(service, "em", em);
    SecurityTestSupport.authenticate(SecurityTestSupport.admin());
  }

  @AfterEach
  void clear() {
    SecurityTestSupport.clear();
  }

  @Test
  void financialYearLabelAprilOnward() {
    assertEquals("25-26", BillingService.financialYearLabel(LocalDate.of(2025, 12, 1)));
    assertEquals("24-25", BillingService.financialYearLabel(LocalDate.of(2025, 2, 1)));
  }

  @Test
  void ledgerCustomerNotFound() {
    when(customers.findById(1L)).thenReturn(Optional.empty());
    assertThrows(ApiException.class, () -> service.ledger(1L, List.of(2026), List.of(1)));
  }

  @Test
  void previewDraftBill() {
    stubCustomerAndVisits(List.of(unbilledVisit()));
    var preview = service.preview(billRequest(false));
    assertEquals("DRAFT", preview.billNo());
    assertFalse(preview.persisted());
    assertEquals(1, preview.ledger().lines().size());
  }

  @Test
  void generateRoutesToPreview() {
    stubCustomerAndVisits(List.of(unbilledVisit()));
    assertEquals("DRAFT", service.generate(billRequest(false)).billNo());
  }

  @Test
  void persistBillRequiresUnbilledLines() {
    stubCustomerAndVisits(emptyVisitList());
    assertThrows(ApiException.class, () -> service.persistBill(billRequest(true)));
  }

  @Test
  void persistBillAssignsInvoiceNo() {
    stubCustomerAndVisits(List.of(unbilledVisit()));
    when(em.createNativeQuery(anyString())).thenReturn(insertSeq, selectSeq);
    when(insertSeq.setParameter(anyInt(), any())).thenReturn(insertSeq);
    when(insertSeq.executeUpdate()).thenReturn(1);
    when(selectSeq.setParameter(anyInt(), any())).thenReturn(selectSeq);
    when(selectSeq.getSingleResult()).thenReturn(7);
    when(invoices.save(any(Invoice.class))).thenAnswer(inv -> {
      Invoice invc = inv.getArgument(0);
      ReflectionTestUtils.setField(invc, "id", 50L);
      return invc;
    });
    when(visits.findAllById(any())).thenAnswer(inv -> {
      @SuppressWarnings("unchecked")
      Iterable<Long> ids = inv.getArgument(0);
      return List.of(unbilledVisit());
    });
    var bill = service.persistBill(billRequest(true));
    assertTrue(bill.persisted());
    assertTrue(bill.billNo().startsWith("PA/"));
  }

  @Test
  void listInvoicesNotFound() {
    when(customers.existsById(1L)).thenReturn(false);
    assertThrows(ApiException.class, () -> service.listInvoices(1L));
  }

  @Test
  void getInvoiceMapsLines() {
    Invoice inv = new Invoice();
    ReflectionTestUtils.setField(inv, "id", 1L);
    inv.setCustomerId(2L);
    inv.setInvoiceNo("PA/X/0001");
    inv.setYearsJson("[2026]");
    inv.setMonthsJson("[1]");
    inv.setAmountTotal(BigDecimal.TEN);
    inv.setAmountPaid(BigDecimal.ZERO);
    inv.setBalanceDue(BigDecimal.TEN);
    inv.setPreviousBalance(BigDecimal.ZERO);
    when(invoices.findById(1L)).thenReturn(Optional.of(inv));
    Customer c = customer();
    when(customers.findById(2L)).thenReturn(Optional.of(c));
    when(visits.sumBalanceByCustomer(2L)).thenReturn(BigDecimal.ZERO);
    assertEquals("PA/X/0001", service.getInvoice(1L).billNo());
  }

  @Test
  void previousBillNotFound() {
    when(invoices.findInvoiceIdsForCustomerBetween(any(), any(), any())).thenReturn(List.of());
    assertThrows(ApiException.class, () -> service.previousBill(billRequest(false)));
  }

  @Test
  void ledgerReturnsLines() {
    stubCustomerAndVisits(List.of(unbilledVisit()));
    var ledger = service.ledger(1L, List.of(2026), List.of(1));
    assertEquals(1, ledger.lines().size());
    assertEquals(1, ledger.unbilledCount());
  }

  @Test
  void listInvoicesForCustomer() {
    when(customers.existsById(1L)).thenReturn(true);
    Invoice inv = new Invoice();
    ReflectionTestUtils.setField(inv, "id", 9L);
    inv.setInvoiceNo("PA/25-26/0001");
    inv.setInvoiceAt(Instant.now());
    inv.setPeriodLabel("Jan 2026");
    inv.setAmountTotal(BigDecimal.TEN);
    inv.setAmountPaid(BigDecimal.ZERO);
    inv.setBalanceDue(BigDecimal.TEN);
    when(invoices.findByCustomerIdOrderByInvoiceAtDesc(1L)).thenReturn(List.of(inv));
    assertEquals(1, service.listInvoices(1L).size());
  }

  @Test
  void previousBillReturnsLatestInvoice() {
    stubCustomerAndVisits(List.of(billedVisit(40L)));
    when(invoices.findInvoiceIdsForCustomerBetween(eq(1L), any(), any())).thenReturn(List.of(40L));
    Invoice inv = new Invoice();
    ReflectionTestUtils.setField(inv, "id", 40L);
    inv.setCustomerId(1L);
    inv.setInvoiceNo("PA/25-26/0040");
    inv.setInvoiceAt(Instant.now());
    inv.setYearsJson("[2026]");
    inv.setMonthsJson("[1]");
    inv.setAmountTotal(BigDecimal.TEN);
    inv.setAmountPaid(BigDecimal.ZERO);
    inv.setBalanceDue(BigDecimal.TEN);
    inv.setPreviousBalance(BigDecimal.ZERO);
    when(invoices.findByIdIn(any())).thenReturn(List.of(inv));
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    when(visits.sumBalanceByCustomer(1L)).thenReturn(BigDecimal.ZERO);
    assertEquals("PA/25-26/0040", service.previousBill(billRequest(false)).billNo());
  }

  @Test
  void previewMultiMonthPeriodLabel() {
    stubCustomerAndVisits(List.of(unbilledVisit()));
    var preview =
        service.preview(new GenerateBillRequest(1L, List.of(2026), List.of(1, 2), false));
    assertTrue(preview.periodLabel().contains("months"));
  }

  @Test
  void previewRejectsEmptyPeriod() {
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    assertThrows(
        ApiException.class,
        () -> service.preview(new GenerateBillRequest(1L, List.of(), List.of(1), false)));
  }

  private GenerateBillRequest billRequest(boolean persist) {
    return new GenerateBillRequest(1L, List.of(2026), List.of(1), persist);
  }

  private void stubCustomerAndVisits(List<Visit> visitList) {
    Customer c = customer();
    when(customers.findById(1L)).thenReturn(Optional.of(c));
    when(visits.sumBalanceByCustomerBefore(eq(1L), any())).thenReturn(BigDecimal.ZERO);
    when(visits.sumBalanceByCustomer(eq(1L))).thenReturn(BigDecimal.ZERO);
    when(visits.findByCustomerIdAndStatusAndVisitAtGreaterThanEqualAndVisitAtLessThanOrderByVisitAtAsc(
            eq(1L), eq(VisitStatus.ACTIVE), any(Instant.class), any(Instant.class)))
        .thenReturn(visitList);
    if (!visitList.isEmpty()) {
      when(visits.findAllById(any())).thenReturn(visitList);
    }
  }

  private static List<Visit> emptyVisitList() {
    return List.of();
  }

  private Visit billedVisit(Long invoiceId) {
    Visit v = unbilledVisit();
    v.setBilledInvoiceId(invoiceId);
    return v;
  }

  private Visit unbilledVisit() {
    Visit v = new Visit();
    v.setId(10L);
    v.setVisitNo("PA-10");
    v.setCustomerId(1L);
    v.setVisitAt(LocalDate.of(2026, 1, 15).atStartOfDay(ZONE).toInstant());
    v.setStatus(VisitStatus.ACTIVE);
    v.setAmountTotal(BigDecimal.valueOf(100));
    v.setAmountPaid(BigDecimal.ZERO);
    v.setBalance(BigDecimal.valueOf(100));
    VisitLine line = new VisitLine();
    line.setProductNameSnap("Jar");
    line.setQtyDiya(2);
    line.setRateSnap(BigDecimal.valueOf(50));
    v.addLine(line);
    return v;
  }

  private static Customer customer() {
    Customer c = new Customer();
    c.setId(1L);
    c.setName("Cust");
    return c;
  }
}