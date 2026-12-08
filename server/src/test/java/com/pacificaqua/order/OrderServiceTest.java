package com.pacificaqua.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.device.FcmPushService;
import com.pacificaqua.domain.Customer;
import com.pacificaqua.domain.Order;
import com.pacificaqua.domain.OrderLine;
import com.pacificaqua.domain.Product;
import com.pacificaqua.domain.User;
import com.pacificaqua.domain.enums.OrderStatus;
import com.pacificaqua.domain.enums.PaymentMode;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.order.OrderDtos.CreateOrderRequest;
import com.pacificaqua.order.OrderDtos.DeliverOrderRequest;
import com.pacificaqua.order.OrderDtos.FieldCreateOrderRequest;
import com.pacificaqua.order.OrderDtos.OrderLineRequest;
import com.pacificaqua.repo.CustomerRepository;
import com.pacificaqua.repo.OrderRepository;
import com.pacificaqua.repo.ProductRepository;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.repo.VisitRepository;
import com.pacificaqua.rolling.RollingService;
import com.pacificaqua.test.SecurityTestSupport;
import com.pacificaqua.visit.VisitDtos.VisitResponse;
import com.pacificaqua.visit.VisitService;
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
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrderServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

  @Mock OrderRepository orders;
  @Mock CustomerRepository customers;
  @Mock UserRepository users;
  @Mock ProductRepository products;
  @Mock VisitRepository visits;
  @Mock VisitService visitService;
  @Mock RollingService rollingService;
  @Mock SimpMessagingTemplate messaging;
  @Mock FcmPushService fcmPush;

  @InjectMocks OrderService service;

  @BeforeEach
  void auth() {
    SecurityTestSupport.authenticate(SecurityTestSupport.admin());
  }

  @AfterEach
  void clear() {
    SecurityTestSupport.clear();
  }

  @Test
  void listDueTodaySetsPending() {
    when(orders.search(eq(OrderStatus.PENDING), any(), any(), eq(true), any(), any()))
        .thenReturn(List.of());
    assertEquals(0, service.list(null, null, null, null, null, null, false, true).size());
  }

  @Test
  void mineUsesHelperFromSecurity() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(7L));
    when(orders.findByHelperIdAndStatusInOrderByScheduledAtAsc(eq(7L), any()))
        .thenReturn(List.of());
    service.mine(null);
    verify(orders).findByHelperIdAndStatusInOrderByScheduledAtAsc(eq(7L), any());
  }

  @Test
  void addressSuggestionsSkipsBlank() {
    when(orders.suggestAddresses("q", 10L)).thenReturn(List.<Object[]>of(new Object[] {"  ", "x"}));
    assertEquals(0, service.addressSuggestions("q", 10L).size());
  }

  @Test
  void createRejectsPastSchedule() {
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    Instant past = LocalDate.now(ZONE).minusDays(2).atStartOfDay(ZONE).toInstant();
    var req =
        new CreateOrderRequest(
            1L, null, past, null, null, null, BigDecimal.ZERO, null, List.of());
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createNotifiesHelper() {
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    when(users.findById(2L)).thenReturn(Optional.of(helper(2L)));
    when(products.findById(3L)).thenReturn(Optional.of(product()));
    when(orders.save(any(Order.class))).thenAnswer(inv -> {
      Order o = inv.getArgument(0);
      o.setId(99L);
      return o;
    });
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(2L)));
    when(products.findAllById(any())).thenReturn(List.of(product()));
    when(visits.sumBalanceGroupedByCustomer(any())).thenReturn(List.of());

    Instant future = LocalDate.now(ZONE).plusDays(1).atStartOfDay(ZONE).toInstant();
    var req =
        new CreateOrderRequest(
            1L,
            2L,
            future,
            "Addr",
            null,
            null,
            BigDecimal.ZERO,
            null,
            List.of(new OrderLineRequest(3L, 2)));
    service.create(req);
    verify(messaging).convertAndSend(eq("/topic/helpers/2/orders"), any(Object.class));
    verify(fcmPush).sendNewOrder(any());
  }

  @Test
  void updateClosedOrderRejected() {
    Order o = new Order();
    o.setStatus(OrderStatus.DELIVERED);
    when(orders.findById(1L)).thenReturn(Optional.of(o));
    var req =
        new CreateOrderRequest(
            1L, null, Instant.now(), null, null, null, BigDecimal.ZERO, null, List.of());
    assertThrows(ApiException.class, () -> service.update(1L, req));
  }

  @Test
  void cancelSetsStatusPrunesAndNotifies() {
    Order o = new Order();
    o.setId(1L);
    o.setCustomerId(1L);
    o.setHelperId(2L);
    o.setScheduledAt(LocalDate.now(ZONE).atStartOfDay(ZONE).toInstant());
    o.setStatus(OrderStatus.PENDING);
    when(orders.findById(1L)).thenReturn(Optional.of(o));
    when(orders.save(o)).thenReturn(o);
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(2L)));
    when(visits.sumBalanceGroupedByCustomer(any())).thenReturn(List.of());
    when(rollingService.pruneCustomerStopsIfNoPendingOrders(eq(1L), any())).thenReturn(1);

    assertEquals(OrderStatus.CANCELLED, service.cancel(1L).status());
    verify(rollingService).pruneCustomerStopsIfNoPendingOrders(eq(1L), any());
    verify(messaging).convertAndSend(eq("/topic/helpers/2/orders"), any(Object.class));
    verify(fcmPush).sendOrderCancelled(any(), eq(2L));
  }

  @Test
  void createFieldAssignsSelfAndInsertsRollingForToday() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(7L));
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    when(products.findById(3L)).thenReturn(Optional.of(product()));
    when(orders.save(any(Order.class)))
        .thenAnswer(
            inv -> {
              Order ord = inv.getArgument(0);
              ord.setId(88L);
              return ord;
            });
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(7L)));
    when(products.findAllById(any())).thenReturn(List.of(product()));
    when(visits.sumBalanceGroupedByCustomer(any())).thenReturn(List.of());

    Instant today = LocalDate.now(ZONE).atTime(10, 0).atZone(ZONE).toInstant();
    var req =
        new FieldCreateOrderRequest(
            1L,
            today,
            "Addr",
            null,
            null,
            List.of(new OrderLineRequest(3L, 1)),
            44L,
            0);
    var dto = service.createField(req);
    assertEquals(7L, dto.helperId());
    verify(rollingService).insertCustomerStop(44L, 1L, 0);
    verify(messaging, never()).convertAndSend(any(String.class), any(Object.class));
    verify(fcmPush, never()).sendNewOrder(any());
  }

  @Test
  void createFieldFutureDateSkipsRollingInsert() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(7L));
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    when(products.findById(3L)).thenReturn(Optional.of(product()));
    when(orders.save(any(Order.class)))
        .thenAnswer(
            inv -> {
              Order ord = inv.getArgument(0);
              ord.setId(89L);
              return ord;
            });
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(7L)));
    when(products.findAllById(any())).thenReturn(List.of(product()));
    when(visits.sumBalanceGroupedByCustomer(any())).thenReturn(List.of());

    Instant future = LocalDate.now(ZONE).plusDays(1).atStartOfDay(ZONE).toInstant();
    var req =
        new FieldCreateOrderRequest(
            1L,
            future,
            null,
            null,
            null,
            List.of(new OrderLineRequest(3L, 1)),
            44L,
            0);
    service.createField(req);
    verify(rollingService, never()).insertCustomerStop(any(), any(), anyInt());
    verify(rollingService, never()).insertCustomerStop(any(), any(), isNull());
  }

  @Test
  void createFieldWithoutRollingSkipsInsert() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(7L));
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    when(products.findById(3L)).thenReturn(Optional.of(product()));
    when(orders.save(any(Order.class)))
        .thenAnswer(
            inv -> {
              Order ord = inv.getArgument(0);
              ord.setId(90L);
              return ord;
            });
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(7L)));
    when(products.findAllById(any())).thenReturn(List.of(product()));
    when(visits.sumBalanceGroupedByCustomer(any())).thenReturn(List.of());

    Instant today = LocalDate.now(ZONE).atTime(10, 0).atZone(ZONE).toInstant();
    var req =
        new FieldCreateOrderRequest(
            1L, today, null, null, null, List.of(new OrderLineRequest(3L, 1)), null, null);
    service.createField(req);
    verify(rollingService, never()).insertCustomerStop(any(), any(), anyInt());
    verify(rollingService, never()).insertCustomerStop(any(), any(), isNull());
  }

  @Test
  void deliverRequiresHelper() {
    Order o = new Order();
    o.setCustomerId(1L);
    when(orders.findById(1L)).thenReturn(Optional.of(o));
    assertThrows(ApiException.class, () -> service.deliver(1L, paymentOnlyDeliver()));
  }

  @Test
  void listDateRangeSwapsWhenInverted() {
    LocalDate from = LocalDate.now(ZONE).minusDays(5);
    LocalDate to = LocalDate.now(ZONE).minusDays(10);
    when(orders.search(any(), any(), any(), anyBoolean(), any(), any())).thenReturn(List.of());
    service.list(null, null, from, to, null, null, null, null);
    verify(orders).search(any(), any(), any(), anyBoolean(), any(), any());
  }

  @Test
  void listSingleDateFilter() {
    LocalDate day = LocalDate.now(ZONE);
    when(orders.search(any(), any(), any(), anyBoolean(), any(), any())).thenReturn(List.of());
    assertEquals(0, service.list(null, day, null, null, null, null, null, null).size());
  }

  @Test
  void listUnassignedOnly() {
    when(orders.search(any(), any(), any(), eq(true), any(), any())).thenReturn(List.of());
    service.list(null, null, null, null, null, null, true, null);
    verify(orders).search(any(), any(), any(), eq(true), any(), any());
  }

  @Test
  void listPopulatesOrderDto() {
    Order o = new Order();
    o.setId(5L);
    o.setCustomerId(1L);
    o.setHelperId(2L);
    o.setScheduledAt(Instant.now());
    o.setStatus(OrderStatus.PENDING);
    OrderLine line = new OrderLine();
    line.setProductId(3L);
    line.setQty(1);
    o.addLine(line);
    when(orders.search(any(), any(), any(), anyBoolean(), any(), any())).thenReturn(List.of(o));
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(2L)));
    when(products.findAllById(any())).thenReturn(List.of(product()));
    java.util.List<Object[]> balances = new java.util.ArrayList<>();
    balances.add(new Object[] {1L, BigDecimal.TEN});
    when(visits.sumBalanceGroupedByCustomer(any())).thenReturn(balances);
    assertEquals("Cust", service.list(null, LocalDate.now(ZONE), null, null, null, null, null, null).get(0).customerName());
  }

  @Test
  void addressSuggestionsKeepsValidRows() {
    java.util.List<Object[]> rows = new java.util.ArrayList<>();
    rows.add(new Object[] {"Addr", "link"});
    rows.add(new Object[] {null, "x"});
    when(orders.suggestAddresses("q", 10L)).thenReturn(rows);
    assertEquals(1, service.addressSuggestions("q", 10L).size());
  }

  @Test
  void createMissingCustomer() {
    when(customers.findById(1L)).thenReturn(Optional.empty());
    Instant future = LocalDate.now(ZONE).plusDays(1).atStartOfDay(ZONE).toInstant();
    var req =
        new CreateOrderRequest(1L, null, future, null, null, null, BigDecimal.ZERO, null, List.of());
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createRequiresSchedule() {
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    var req =
        new CreateOrderRequest(1L, null, null, null, null, null, BigDecimal.ZERO, null, List.of());
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createAdvanceRequiresPaymentMode() {
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    Instant future = LocalDate.now(ZONE).plusDays(1).atStartOfDay(ZONE).toInstant();
    var req =
        new CreateOrderRequest(
            1L, null, future, null, null, null, BigDecimal.TEN, null, List.of());
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createWithAdvancePostsVisit() {
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    when(orders.save(any(Order.class))).thenAnswer(inv -> {
      Order ord = inv.getArgument(0);
      ord.setId(50L);
      return ord;
    });
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(visits.sumBalanceGroupedByCustomer(any())).thenReturn(List.of());
    Instant future = LocalDate.now(ZONE).plusDays(1).atStartOfDay(ZONE).toInstant();
    var req =
        new CreateOrderRequest(
            1L, null, future, "Addr", null, null, BigDecimal.TEN, PaymentMode.CASH, List.of());
    service.create(req);
    verify(visitService).create(any());
  }

  @Test
  void updateReduceAdvanceRejected() {
    Order o = new Order();
    o.setStatus(OrderStatus.PENDING);
    o.setAdvancePaid(BigDecimal.TEN);
    when(orders.findById(1L)).thenReturn(Optional.of(o));
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    Instant future = LocalDate.now(ZONE).plusDays(1).atStartOfDay(ZONE).toInstant();
    var req =
        new CreateOrderRequest(
            1L, null, future, null, null, null, BigDecimal.ONE, PaymentMode.CASH, List.of());
    assertThrows(ApiException.class, () -> service.update(1L, req));
  }

  @Test
  void updateNotifiesWhenHelperChanges() {
    Order o = new Order();
    o.setId(1L);
    o.setCustomerId(1L);
    o.setStatus(OrderStatus.PENDING);
    o.setAdvancePaid(BigDecimal.ZERO);
    when(orders.findById(1L)).thenReturn(Optional.of(o));
    when(customers.findById(1L)).thenReturn(Optional.of(customer()));
    when(users.findById(2L)).thenReturn(Optional.of(helper(2L)));
    when(orders.save(o)).thenReturn(o);
    when(customers.findAllById(any())).thenReturn(List.of(customer()));
    when(users.findAllById(any())).thenReturn(List.of(helper(2L)));
    when(visits.sumBalanceGroupedByCustomer(any())).thenReturn(List.of());
    Instant future = LocalDate.now(ZONE).plusDays(1).atStartOfDay(ZONE).toInstant();
    var req =
        new CreateOrderRequest(
            1L, 2L, future, null, null, null, BigDecimal.ZERO, null, List.of());
    service.update(1L, req);
    verify(messaging).convertAndSend(eq("/topic/helpers/2/orders"), any(Object.class));
  }

  @Test
  void deliverCancelledOrderRejected() {
    Order o = new Order();
    o.setStatus(OrderStatus.CANCELLED);
    when(orders.findById(1L)).thenReturn(Optional.of(o));
    assertThrows(ApiException.class, () -> service.deliver(1L, paymentOnlyDeliver()));
  }

  @Test
  void deliverCreatesVisit() {
    Order o = new Order();
    o.setId(1L);
    o.setCustomerId(1L);
    o.setHelperId(2L);
    when(orders.findById(1L)).thenReturn(Optional.of(o));
    VisitResponse vr = new VisitResponse(
        1L, "PA-1", 1L, "C", null, null, null, null, 2L, "H", null, null,
        Instant.now(), PaymentMode.CASH, null, BigDecimal.ZERO, BigDecimal.ZERO,
        BigDecimal.ZERO, null, com.pacificaqua.domain.enums.VisitStatus.ACTIVE, List.of());
    when(visitService.create(any())).thenReturn(vr);
    when(orders.save(o)).thenReturn(o);
    service.deliver(1L, paymentOnlyDeliver());
    verify(visitService).create(any());
    assertEquals(OrderStatus.DELIVERED, o.getStatus());
  }

  private static DeliverOrderRequest paymentOnlyDeliver() {
    return new DeliverOrderRequest(
        List.of(), BigDecimal.ZERO, PaymentMode.CASH, null, Instant.now());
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

  private static Product product() {
    Product p = new Product();
    p.setId(3L);
    p.setName("Jar");
    return p;
  }
}