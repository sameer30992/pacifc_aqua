package com.pacificaqua.visit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.Customer;
import com.pacificaqua.domain.Payment;
import com.pacificaqua.domain.Product;
import com.pacificaqua.domain.User;
import com.pacificaqua.domain.Visit;
import com.pacificaqua.domain.VisitAudit;
import com.pacificaqua.domain.VisitLine;
import com.pacificaqua.domain.enums.PaymentMode;
import com.pacificaqua.domain.enums.PaymentStatus;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.domain.enums.VisitStatus;
import com.pacificaqua.product.FifoInventoryService;
import com.pacificaqua.repo.CustomerRepository;
import com.pacificaqua.repo.PaymentRepository;
import com.pacificaqua.repo.PlantTripRepository;
import com.pacificaqua.repo.ProductRepository;
import com.pacificaqua.repo.RollingSessionRepository;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.repo.VisitAuditRepository;
import com.pacificaqua.repo.VisitRepository;
import com.pacificaqua.rolling.RollingService;
import com.pacificaqua.test.SecurityTestSupport;
import com.pacificaqua.visit.VisitDtos.CreateVisitRequest;
import com.pacificaqua.visit.VisitDtos.LineRequest;
import com.pacificaqua.visit.VisitDtos.PaymentRequest;
import com.pacificaqua.visit.VisitDtos.UpdateVisitRequest;
import com.pacificaqua.visit.VisitDtos.VoidRequest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class VisitServiceTest {

  @Mock VisitRepository visits;
  @Mock PaymentRepository payments;
  @Mock CustomerRepository customers;
  @Mock ProductRepository products;
  @Mock UserRepository users;
  @Mock PlantTripRepository plantTrips;
  @Mock RollingSessionRepository rollingSessions;
  @Mock RollingService rollingService;
  @Mock VisitAuditRepository visitAudits;
  @Mock FifoInventoryService fifo;
  @Spy ObjectMapper objectMapper = new ObjectMapper();
  @Mock EntityManager em;
  @Mock Query visitSeqUpdate;
  @Mock Query visitSeqSelect;

  @InjectMocks VisitService service;

  @BeforeEach
  void setup() {
    ReflectionTestUtils.setField(service, "em", em);
    SecurityTestSupport.authenticate(SecurityTestSupport.admin());
    when(em.createNativeQuery("UPDATE visit_sequences SET last_seq = last_seq + 1 WHERE id = 1"))
        .thenReturn(visitSeqUpdate);
    when(visitSeqUpdate.executeUpdate()).thenReturn(1);
    when(em.createNativeQuery("SELECT last_seq FROM visit_sequences WHERE id = 1"))
        .thenReturn(visitSeqSelect);
    when(visitSeqSelect.getSingleResult()).thenReturn(1);
    when(rollingService.findAssignedRollingIdForUser(any())).thenReturn(Optional.empty());
  }

  @AfterEach
  void clear() {
    SecurityTestSupport.clear();
  }

  @Test
  void listScopesHelper() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(9L));
    Visit v = visit(1L);
    Page<Visit> page = new PageImpl<>(List.of(v));
    when(visits.searchSimple(any(), any(), any(), eq(9L), any(), any(Pageable.class)))
        .thenReturn(page);
    when(visits.findWithLinesByIdIn(any())).thenReturn(List.of(v));
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(9L)));
    assertEquals(1, service.list(null, null, null, null, null, null, null, null, 0, 20).content().size());
  }

  @Test
  void listRejectsInvalidDate() {
    assertThrows(ApiException.class, () -> service.list("bad", null, null, null, null, null, null, null, 0, 20));
  }

  @Test
  void createIdempotentByClientRequestId() {
    Visit existing = visit(5L);
    when(visits.findByClientRequestId("idem")).thenReturn(Optional.of(existing));
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(1L)));
    var req =
        new CreateVisitRequest(
            1L, null, Instant.now(), List.of(), BigDecimal.TEN, PaymentMode.CASH, null, "idem");
    assertEquals(5L, service.create(req).id());
  }

  @Test
  void createPaymentOnlyAdmin() {
    when(visits.findByClientRequestId(any())).thenReturn(Optional.empty());
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    when(rollingService.findOpenSessionForUser(any())).thenReturn(Optional.empty());
    when(plantTrips.findFirstByHelperIdAndStatusOrderByStartedAtDesc(any(), any()))
        .thenReturn(Optional.empty());
    when(visits.save(any(Visit.class))).thenAnswer(inv -> {
      Visit v = inv.getArgument(0);
      v.setId(20L);
      return v;
    });
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(1L)));

    var req =
        new CreateVisitRequest(
            1L, null, Instant.now(), List.of(), BigDecimal.valueOf(50), PaymentMode.UPI, "pay", null);
    var resp = service.create(req);
    assertEquals(BigDecimal.valueOf(50), resp.amountPaid());
    verify(payments).save(any(Payment.class));
    verify(visitAudits).save(any(VisitAudit.class));
  }

  @Test
  void createWithLineDeductsFactoryStock() {
    when(visits.findByClientRequestId(any())).thenReturn(Optional.empty());
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    when(rollingService.findOpenSessionForUser(any())).thenReturn(Optional.empty());
    when(plantTrips.findFirstByHelperIdAndStatusOrderByStartedAtDesc(any(), any()))
        .thenReturn(Optional.empty());
    Product jar = jarProduct();
    when(products.findById(2L)).thenReturn(Optional.of(jar));
    when(fifo.consume(2L, 1)).thenReturn(BigDecimal.ONE);
    when(visits.save(any(Visit.class))).thenAnswer(inv -> {
      Visit v = inv.getArgument(0);
      v.setId(30L);
      return v;
    });
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(1L)));

    var req =
        new CreateVisitRequest(
            1L,
            null,
            Instant.now(),
            List.of(new LineRequest(2L, 1, 0)),
            BigDecimal.TEN,
            PaymentMode.CASH,
            null,
            null);
    service.create(req);
    assertEquals(9, jar.getStock());
  }

  @Test
  void createHelperWithoutVanRejected() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(8L));
    when(visits.findByClientRequestId(any())).thenReturn(Optional.empty());
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    when(rollingService.findOpenSessionForUser(8L)).thenReturn(Optional.empty());
    when(plantTrips.findFirstByHelperIdAndStatusOrderByStartedAtDesc(eq(8L), any()))
        .thenReturn(Optional.empty());
    when(products.findById(2L)).thenReturn(Optional.of(jarProduct()));
    var req =
        new CreateVisitRequest(
            1L,
            8L,
            Instant.now(),
            List.of(new LineRequest(2L, 1, 0)),
            BigDecimal.TEN,
            PaymentMode.CASH,
            null,
            null);
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void getNotFound() {
    when(visits.findById(1L)).thenReturn(Optional.empty());
    assertThrows(ApiException.class, () -> service.get(1L));
  }

  @Test
  void auditsNotFound() {
    when(visits.existsById(1L)).thenReturn(false);
    assertThrows(ApiException.class, () -> service.audits(1L));
  }

  @Test
  void updateVoidVisitRejected() {
    Visit v = visit(1L);
    v.setStatus(VisitStatus.VOID);
    when(visits.findById(1L)).thenReturn(Optional.of(v));
    assertThrows(
        ApiException.class,
        () ->
            service.update(
                1L,
                new UpdateVisitRequest(
                    null, Instant.now(), List.of(), BigDecimal.ZERO, PaymentMode.CASH, null)));
  }

  @Test
  void addPaymentExceedsBalance() {
    Visit v = visit(1L);
    v.setAmountTotal(BigDecimal.TEN);
    v.setAmountPaid(BigDecimal.ZERO);
    when(visits.findById(1L)).thenReturn(Optional.of(v));
    assertThrows(
        ApiException.class,
        () -> service.addPayment(1L, new PaymentRequest(BigDecimal.valueOf(20), PaymentMode.CASH)));
  }

  @Test
  void addPaymentSuccess() {
    Visit v = visit(1L);
    v.setAmountTotal(BigDecimal.TEN);
    v.setAmountPaid(BigDecimal.valueOf(3));
    when(visits.findById(1L)).thenReturn(Optional.of(v));
    when(visits.save(v)).thenReturn(v);
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(1L)));
    service.addPayment(1L, new PaymentRequest(BigDecimal.valueOf(5), PaymentMode.CASH));
    assertEquals(BigDecimal.valueOf(8), v.getAmountPaid());
    assertEquals(PaymentStatus.PARTIAL, v.getPaymentStatus());
  }

  @Test
  void voidVisitAlreadyVoidIsIdempotent() {
    Visit v = visit(1L);
    v.setStatus(VisitStatus.VOID);
    when(visits.findById(1L)).thenReturn(Optional.of(v));
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(1L)));
    assertEquals(VisitStatus.VOID, service.voidVisit(1L, new VoidRequest("x", false)).status());
  }

  @Test
  void voidBilledRejected() {
    Visit v = visit(1L);
    v.setBilledInvoiceId(99L);
    when(visits.findById(1L)).thenReturn(Optional.of(v));
    assertThrows(
        ApiException.class, () -> service.voidVisit(1L, new VoidRequest("reason", false)));
  }

  private static Visit visit(Long id) {
    Visit v = new Visit();
    v.setId(id);
    v.setVisitNo("PA-00" + id);
    v.setCustomerId(1L);
    v.setHelperId(1L);
    v.setVisitAt(Instant.now());
    v.setPaymentMode(PaymentMode.CASH);
    v.setPaymentStatus(PaymentStatus.PENDING);
    v.setAmountTotal(BigDecimal.ZERO);
    v.setAmountPaid(BigDecimal.ZERO);
    v.setBalance(BigDecimal.ZERO);
    v.setStatus(VisitStatus.ACTIVE);
    return v;
  }

  private static Customer customer() {
    Customer c = new Customer();
    c.setId(1L);
    c.setName("Cust");
    return c;
  }

  private static User helper(Long id) {
    User u = new User();
    u.setId(id);
    u.setName("H");
    u.setRole(UserRole.HELPER);
    u.setStatus(UserStatus.ACTIVE);
    return u;
  }

  private static Product jarProduct() {
    Product p = new Product();
    p.setId(2L);
    p.setName("20L Jar");
    p.setCategory("Jar");
    p.setUnit("jar");
    p.setDefaultRate(BigDecimal.TEN);
    p.setStock(10);
    return p;
  }
}