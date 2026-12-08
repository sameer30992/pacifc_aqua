package com.pacificaqua.visit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.Customer;
import com.pacificaqua.domain.PlantTrip;
import com.pacificaqua.domain.PlantTripLine;
import com.pacificaqua.domain.Product;
import com.pacificaqua.domain.User;
import com.pacificaqua.domain.Visit;
import com.pacificaqua.domain.VisitAudit;
import com.pacificaqua.domain.VisitLine;
import com.pacificaqua.domain.enums.PaymentMode;
import com.pacificaqua.domain.enums.PaymentStatus;
import com.pacificaqua.domain.enums.PlantTripStatus;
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
import com.pacificaqua.visit.VisitDtos.UpdateVisitRequest;
import com.pacificaqua.visit.VisitDtos.VoidRequest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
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
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class VisitServiceMoreTest {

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
    when(visitSeqSelect.getSingleResult()).thenReturn(42);
    when(rollingService.findOpenSessionForUser(any())).thenReturn(Optional.empty());
    when(rollingService.findAssignedRollingIdForUser(any())).thenReturn(Optional.empty());
    when(plantTrips.findFirstByHelperIdAndStatusOrderByStartedAtDesc(any(), any()))
        .thenReturn(Optional.empty());
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(1L)));
    when(visits.save(any(Visit.class))).thenAnswer(inv -> {
      Visit v = inv.getArgument(0);
      if (v.getId() == null) v.setId(100L);
      return v;
    });
  }

  @AfterEach
  void clear() {
    SecurityTestSupport.clear();
  }

  @Test
  void createRejectsCustomerMissing() {
    when(customers.findById(1L)).thenReturn(Optional.empty());
    assertThrows(
        ApiException.class,
        () ->
            service.create(
                new CreateVisitRequest(
                    1L, null, Instant.now(), List.of(), BigDecimal.TEN, PaymentMode.CASH, null, null)));
  }

  @Test
  void createRejectsNegativeQty() {
    when(products.findById(2L)).thenReturn(Optional.of(jar()));
    assertThrows(
        ApiException.class,
        () ->
            service.create(
                new CreateVisitRequest(
                    1L,
                    null,
                    Instant.now(),
                    List.of(new LineRequest(2L, -1, 0)),
                    BigDecimal.ZERO,
                    PaymentMode.CASH,
                    null,
                    null)));
  }

  @Test
  void createRejectsEmptyReturnOnBottle() {
    Product bottle = bottle();
    when(products.findById(3L)).thenReturn(Optional.of(bottle));
    assertThrows(
        ApiException.class,
        () ->
            service.create(
                new CreateVisitRequest(
                    1L,
                    null,
                    Instant.now(),
                    List.of(new LineRequest(3L, 0, 1)),
                    BigDecimal.ZERO,
                    PaymentMode.CASH,
                    null,
                    null)));
  }

  @Test
  void createRejectsBlankLine() {
    when(products.findById(2L)).thenReturn(Optional.of(jar()));
    assertThrows(
        ApiException.class,
        () ->
            service.create(
                new CreateVisitRequest(
                    1L,
                    null,
                    Instant.now(),
                    List.of(new LineRequest(2L, 0, 0)),
                    BigDecimal.ZERO,
                    PaymentMode.CASH,
                    null,
                    null)));
  }

  @Test
  void createRejectsPaymentOnlyZero() {
    assertThrows(
        ApiException.class,
        () ->
            service.create(
                new CreateVisitRequest(
                    1L, null, Instant.now(), List.of(), BigDecimal.ZERO, PaymentMode.CASH, null, null)));
  }

  @Test
  void createRejectsNegativePaid() {
    when(products.findById(2L)).thenReturn(Optional.of(jar()));
    when(fifo.consume(2L, 1)).thenReturn(BigDecimal.ONE);
    assertThrows(
        ApiException.class,
        () ->
            service.create(
                new CreateVisitRequest(
                    1L,
                    null,
                    Instant.now(),
                    List.of(new LineRequest(2L, 1, 0)),
                    new BigDecimal("-1"),
                    PaymentMode.CASH,
                    null,
                    null)));
  }

  @Test
  void createWithEmptiesOnJar() {
    Product jar = jar();
    when(products.findById(2L)).thenReturn(Optional.of(jar));
    when(fifo.consume(2L, 1)).thenReturn(BigDecimal.ONE);
    var resp =
        service.create(
            new CreateVisitRequest(
                1L,
                null,
                Instant.now(),
                List.of(new LineRequest(2L, 1, 2)),
                BigDecimal.TEN,
                PaymentMode.CASH,
                "ok",
                null));
    assertEquals(100L, resp.id());
    assertEquals(1, resp.lines().size());
  }

  @Test
  void createFromPlantVanDeductsTripNotFactory() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(8L));
    when(users.findAllById(any())).thenReturn(List.of(helper(8L)));
    PlantTrip trip = openTrip(8L);
    when(plantTrips.findFirstByHelperIdAndStatusOrderByStartedAtDesc(eq(8L), eq(PlantTripStatus.LOADED)))
        .thenReturn(Optional.of(trip));
    when(visits.sumGivenEmptyByProductSince(eq(8L), any())).thenReturn(new ArrayList<>());
    Product jar = jar();
    when(products.findById(2L)).thenReturn(Optional.of(jar));
    when(fifo.consume(2L, 1)).thenReturn(BigDecimal.ONE);
    when(plantTrips.save(any(PlantTrip.class))).thenAnswer(inv -> inv.getArgument(0));

    int stockBefore = jar.getStock();
    service.create(
        new CreateVisitRequest(
            1L,
            8L,
            Instant.now(),
            List.of(new LineRequest(2L, 1, 0)),
            BigDecimal.TEN,
            PaymentMode.CASH,
            null,
            null));
    assertEquals(stockBefore, jar.getStock());
    verify(plantTrips).save(any(PlantTrip.class));
  }

  @Test
  void getAndAuditsSuccess() {
    Visit v = visit(7L);
    when(visits.findById(7L)).thenReturn(Optional.of(v));
    when(visits.existsById(7L)).thenReturn(true);
    VisitAudit audit = new VisitAudit();
    ReflectionTestUtils.setField(audit, "id", 1L);
    audit.setVisitId(7L);
    audit.setAction("CREATE");
    audit.setActorId(1L);
    audit.setActorName("A");
    audit.setSummary("s");
    when(visitAudits.findByVisitIdOrderByCreatedAtDesc(7L)).thenReturn(List.of(audit));
    assertEquals(7L, service.get(7L).id());
    assertEquals(1, service.audits(7L).size());
  }

  @Test
  void voidRestoresFactoryStock() {
    Visit v = visit(1L);
    VisitLine line = new VisitLine();
    line.setProductId(2L);
    line.setProductNameSnap("Jar");
    line.setRateSnap(BigDecimal.TEN);
    line.setQtyDiya(2);
    line.setQtyMila(0);
    line.setLineAmount(new BigDecimal("20"));
    v.addLine(line);
    v.setAmountTotal(new BigDecimal("20"));
    Product jar = jar();
    jar.setStock(5);
    when(visits.findById(1L)).thenReturn(Optional.of(v));
    when(products.findById(2L)).thenReturn(Optional.of(jar));
    when(visits.save(v)).thenReturn(v);

    service.voidVisit(1L, new VoidRequest("mistake", true));
    assertEquals(VisitStatus.VOID, v.getStatus());
    assertEquals(7, jar.getStock());
  }

  @Test
  void updateReplacesLines() {
    Visit v = visit(1L);
    when(visits.findById(1L)).thenReturn(Optional.of(v));
    when(products.findById(2L)).thenReturn(Optional.of(jar()));
    when(fifo.consume(eq(2L), anyInt())).thenReturn(BigDecimal.ONE);
    when(visits.save(v)).thenReturn(v);

    var resp =
        service.update(
            1L,
            new UpdateVisitRequest(
                null,
                Instant.now(),
                List.of(new LineRequest(2L, 1, 0)),
                BigDecimal.TEN,
                PaymentMode.UPI,
                "upd"));
    assertEquals(PaymentMode.UPI, resp.paymentMode());
  }

  @Test
  void updateRejectsBilled() {
    Visit v = visit(1L);
    v.setBilledInvoiceId(5L);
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
  void createProductMissing() {
    when(products.findById(99L)).thenReturn(Optional.empty());
    assertThrows(
        ApiException.class,
        () ->
            service.create(
                new CreateVisitRequest(
                    1L,
                    null,
                    Instant.now(),
                    List.of(new LineRequest(99L, 1, 0)),
                    BigDecimal.ZERO,
                    PaymentMode.CASH,
                    null,
                    null)));
  }

  @Test
  void voidWithoutStockRestore() {
    Visit v = visit(1L);
    VisitLine line = new VisitLine();
    line.setProductId(2L);
    line.setQtyDiya(1);
    line.setQtyMila(0);
    line.setLineAmount(BigDecimal.TEN);
    line.setRateSnap(BigDecimal.TEN);
    line.setProductNameSnap("Jar");
    v.addLine(line);
    when(visits.findById(1L)).thenReturn(Optional.of(v));
    when(visits.save(v)).thenReturn(v);
    service.voidVisit(1L, new VoidRequest("x", false));
    assertEquals(VisitStatus.VOID, v.getStatus());
  }

  @Test
  void addPaymentRejectsVoidVisit() {
    Visit v = visit(1L);
    v.setStatus(VisitStatus.VOID);
    when(visits.findById(1L)).thenReturn(Optional.of(v));
    assertThrows(
        ApiException.class,
        () ->
            service.addPayment(
                1L, new com.pacificaqua.visit.VisitDtos.PaymentRequest(BigDecimal.ONE, PaymentMode.CASH)));
  }

  @Test
  void addPaymentRejectsNonPositive() {
    Visit v = visit(1L);
    v.setAmountTotal(BigDecimal.TEN);
    when(visits.findById(1L)).thenReturn(Optional.of(v));
    assertThrows(
        ApiException.class,
        () ->
            service.addPayment(
                1L,
                new com.pacificaqua.visit.VisitDtos.PaymentRequest(BigDecimal.ZERO, PaymentMode.CASH)));
  }

  private static PlantTrip openTrip(Long helperId) {
    PlantTrip trip = new PlantTrip();
    ReflectionTestUtils.setField(trip, "id", 50L);
    trip.setHelperId(helperId);
    trip.setStatus(PlantTripStatus.LOADED);
    trip.setStartedAt(Instant.now().minusSeconds(3600));
    PlantTripLine line = new PlantTripLine();
    line.setProductId(2L);
    line.setQtyLifted(10);
    line.setQtyDelivered(0);
    line.setQtyEmpties(0);
    trip.addLine(line);
    return trip;
  }

  private static Visit visit(Long id) {
    Visit v = new Visit();
    v.setId(id);
    v.setVisitNo("PA-" + id);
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

  private static Product jar() {
    Product p = new Product();
    p.setId(2L);
    p.setName("20L Jar");
    p.setCategory("Jar");
    p.setUnit("jar");
    p.setCode("jar");
    p.setDefaultRate(BigDecimal.TEN);
    p.setStock(10);
    return p;
  }

  private static Product bottle() {
    Product p = new Product();
    p.setId(3L);
    p.setName("1L Bottle");
    p.setCategory("Bottle");
    p.setUnit("bottle");
    p.setDefaultRate(BigDecimal.ONE);
    p.setStock(100);
    return p;
  }
}
