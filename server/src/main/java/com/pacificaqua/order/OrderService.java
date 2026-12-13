package com.pacificaqua.order;

import com.pacificaqua.auth.SecurityUtils;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.common.MoneyLimits;
import com.pacificaqua.device.FcmPushService;
import com.pacificaqua.domain.Customer;
import com.pacificaqua.domain.Order;
import com.pacificaqua.domain.OrderLine;
import com.pacificaqua.domain.Product;
import com.pacificaqua.domain.User;
import com.pacificaqua.domain.enums.OrderPriority;
import com.pacificaqua.domain.enums.OrderStatus;
import com.pacificaqua.domain.enums.PaymentMode;
import com.pacificaqua.order.OrderDtos.*;
import com.pacificaqua.repo.*;
import com.pacificaqua.rolling.RollingService;
import com.pacificaqua.visit.VisitDtos.CreateVisitRequest;
import com.pacificaqua.visit.VisitDtos.VisitResponse;
import com.pacificaqua.visit.VisitService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
  private static final Logger log = LoggerFactory.getLogger(OrderService.class);
  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

  private final OrderRepository orders;
  private final CustomerRepository customers;
  private final UserRepository users;
  private final ProductRepository products;
  private final VisitRepository visits;
  private final VisitService visitService;
  private final RollingService rollingService;
  private final SimpMessagingTemplate messaging;
  private final FcmPushService fcmPush;

  public OrderService(
      OrderRepository orders,
      CustomerRepository customers,
      UserRepository users,
      ProductRepository products,
      VisitRepository visits,
      VisitService visitService,
      RollingService rollingService,
      SimpMessagingTemplate messaging,
      FcmPushService fcmPush) {
    this.orders = orders;
    this.customers = customers;
    this.users = users;
    this.products = products;
    this.visits = visits;
    this.visitService = visitService;
    this.rollingService = rollingService;
    this.messaging = messaging;
    this.fcmPush = fcmPush;
  }

  @Transactional(readOnly = true)
  public List<OrderResponse> list(
      OrderStatus status,
      LocalDate date,
      LocalDate fromDate,
      LocalDate toDate,
      Long customerId,
      Long helperId,
      Boolean unassigned,
      Boolean dueToday) {
    Instant from = null;
    Instant to = null;
    boolean onlyUnassigned = Boolean.TRUE.equals(unassigned) || Boolean.TRUE.equals(dueToday);

    if (Boolean.TRUE.equals(dueToday)) {
      LocalDate today = LocalDate.now(ZONE);
      from = today.atStartOfDay(ZONE).toInstant();
      to = today.plusDays(1).atStartOfDay(ZONE).toInstant();
      if (status == null) status = OrderStatus.PENDING;
    } else if (fromDate != null || toDate != null) {
      LocalDate start = fromDate != null ? fromDate : toDate;
      LocalDate end = toDate != null ? toDate : fromDate;
      if (end.isBefore(start)) {
        LocalDate tmp = start;
        start = end;
        end = tmp;
      }
      from = start.atStartOfDay(ZONE).toInstant();
      to = end.plusDays(1).atStartOfDay(ZONE).toInstant();
    } else if (date != null) {
      from = date.atStartOfDay(ZONE).toInstant();
      to = date.plusDays(1).atStartOfDay(ZONE).toInstant();
    } else if (customerId == null) {
      // Default window when desk opens Orders with no filters — avoid full history.
      LocalDate today = LocalDate.now(ZONE);
      from = today.minusDays(30).atStartOfDay(ZONE).toInstant();
      to = today.plusDays(1).atStartOfDay(ZONE).toInstant();
    }

    return toDtoList(orders.search(status, helperId, customerId, onlyUnassigned, from, to));
  }

  @Transactional(readOnly = true)
  public List<OrderResponse> mine(OrderStatus status) {
    Long helperId = SecurityUtils.requireUser().getId();
    List<OrderStatus> statuses = status == null
        ? List.of(OrderStatus.PENDING, OrderStatus.DELAYED)
        : List.of(status);
    // Field inbox uses customer-store outstanding; skip balance GROUP BY here.
    return toDtoList(orders.findByHelperIdAndStatusInOrderByScheduledAtAsc(helperId, statuses), false);
  }

  @Transactional(readOnly = true)
  public List<AddressSuggestion> addressSuggestions(String q, Long customerId) {
    String query = q == null ? "" : q.trim();
    Long cust = customerId == null ? -1L : customerId;
    List<AddressSuggestion> out = new ArrayList<>();
    for (Object[] row : orders.suggestAddresses(query, cust)) {
      String address = row[0] == null ? null : String.valueOf(row[0]);
      String mapLink = row[1] == null ? null : String.valueOf(row[1]);
      if (address == null || address.isBlank()) continue;
      out.add(new AddressSuggestion(address, blankToNull(mapLink)));
    }
    return out;
  }

  @Transactional
  public OrderResponse create(CreateOrderRequest req) {
    customers.findById(req.customerId()).orElseThrow(() -> ApiException.notFound("Customer not found"));
    requireScheduledNotPast(req.scheduledAt());
    Long helperId = req.helperId();
    if (helperId != null) {
      users.findById(helperId).orElseThrow(() -> ApiException.notFound("Helper not found"));
    }

    BigDecimal advance = normalizeAdvanceAmount(req.advancePaid());
    PaymentMode advanceMode = requireAdvanceMode(advance, req.advancePaymentMode());

    Order order = new Order();
    order.setCustomerId(req.customerId());
    order.setHelperId(helperId);
    order.setPriority(OrderPriority.NORMAL);
    order.setExpectedHours(null);
    order.setScheduledAt(req.scheduledAt());
    order.setDeliveryAddress(blankToNull(req.deliveryAddress()));
    order.setMapLink(blankToNull(req.mapLink()));
    order.setNotes(blankToNull(req.notes()));
    order.setAdvancePaid(advance);
    order.setAdvancePaymentMode(advanceMode);
    order.setStatus(OrderStatus.PENDING);
    order.setCreatedBy(SecurityUtils.requireUser().getId());
    applyLines(order, req.lines());

    Order saved = orders.save(order);
    postAdvanceVisit(saved, advance, advanceMode, "order-advance-" + saved.getId());
    OrderResponse dto = toDto(saved);
    if (dto.helperId() != null) {
      notifyHelper(dto);
    }
    return dto;
  }

  /** Field mid-rolling order — always assigned to the caller; no self-push. */
  @Transactional
  public OrderResponse createField(FieldCreateOrderRequest req) {
    Long me = SecurityUtils.requireUser().getId();
    customers.findById(req.customerId()).orElseThrow(() -> ApiException.notFound("Customer not found"));
    requireScheduledNotPast(req.scheduledAt());
    if (req.lines() == null || req.lines().isEmpty()) {
      throw ApiException.badRequest("Add at least one product");
    }

    Order order = new Order();
    order.setCustomerId(req.customerId());
    order.setHelperId(me);
    order.setPriority(OrderPriority.NORMAL);
    order.setExpectedHours(null);
    order.setScheduledAt(req.scheduledAt());
    order.setDeliveryAddress(blankToNull(req.deliveryAddress()));
    order.setMapLink(blankToNull(req.mapLink()));
    order.setNotes(blankToNull(req.notes()));
    order.setAdvancePaid(BigDecimal.ZERO);
    order.setAdvancePaymentMode(null);
    order.setStatus(OrderStatus.PENDING);
    order.setCreatedBy(me);
    applyLines(order, req.lines());

    Order saved = orders.save(order);
    // Only mutate today's rolling queue. Future-day orders stay off rolling until admin assigns.
    if (req.rollingId() != null && isScheduledToday(req.scheduledAt())) {
      rollingService.insertCustomerStop(req.rollingId(), req.customerId(), req.activeInsertIndex());
    }
    return toDto(saved);
  }

  @Transactional
  public OrderResponse update(Long id, CreateOrderRequest req) {
    Order order = orders.findById(id).orElseThrow(() -> ApiException.notFound("Order not found"));
    if (order.getStatus() == OrderStatus.DELIVERED || order.getStatus() == OrderStatus.CANCELLED) {
      throw ApiException.badRequest("Cannot edit closed order");
    }
    customers.findById(req.customerId()).orElseThrow(() -> ApiException.notFound("Customer not found"));
    requireScheduledNotPast(req.scheduledAt());

    Long previousHelper = order.getHelperId();
    Long helperId = req.helperId();
    if (helperId != null) {
      users.findById(helperId).orElseThrow(() -> ApiException.notFound("Helper not found"));
    }

    BigDecimal previousAdvance =
        order.getAdvancePaid() == null ? BigDecimal.ZERO : order.getAdvancePaid();
    BigDecimal advance = normalizeAdvanceAmount(req.advancePaid());
    if (advance.compareTo(previousAdvance) < 0) {
      throw ApiException.badRequest(
          "Cannot reduce advance · remove the payment from Billing if needed");
    }
    PaymentMode advanceMode = advance.compareTo(BigDecimal.ZERO) > 0
        ? requireAdvanceMode(advance, req.advancePaymentMode() != null
            ? req.advancePaymentMode()
            : order.getAdvancePaymentMode())
        : null;
    BigDecimal delta = advance.subtract(previousAdvance);

    order.setCustomerId(req.customerId());
    order.setHelperId(helperId);
    order.setScheduledAt(req.scheduledAt());
    order.setDeliveryAddress(blankToNull(req.deliveryAddress()));
    order.setMapLink(blankToNull(req.mapLink()));
    order.setNotes(blankToNull(req.notes()));
    order.setAdvancePaid(advance);
    order.setAdvancePaymentMode(advanceMode);
    order.getLines().clear();
    applyLines(order, req.lines());

    Order saved = orders.save(order);
    if (delta.compareTo(BigDecimal.ZERO) > 0) {
      postAdvanceVisit(
          saved,
          delta,
          advanceMode,
          "order-advance-" + saved.getId() + "-" + System.currentTimeMillis());
    }
    OrderResponse dto = toDto(saved);
    boolean helperAssignedOrChanged =
        dto.helperId() != null && !Objects.equals(previousHelper, dto.helperId());
    if (helperAssignedOrChanged) {
      notifyHelper(dto);
    }
    return dto;
  }

  @Transactional
  public OrderResponse cancel(Long id) {
    Order order = orders.findById(id).orElseThrow(() -> ApiException.notFound("Order not found"));
    if (order.getStatus() == OrderStatus.DELIVERED) {
      throw ApiException.badRequest("Cannot cancel a delivered order");
    }
    if (order.getStatus() == OrderStatus.CANCELLED) {
      return toDto(order);
    }
    Long previousHelper = order.getHelperId();
    Long customerId = order.getCustomerId();
    Instant scheduledAt = order.getScheduledAt() != null ? order.getScheduledAt() : order.getCreatedAt();
    LocalDate day =
        scheduledAt == null
            ? LocalDate.now(ZONE)
            : scheduledAt.atZone(ZONE).toLocalDate();

    order.setStatus(OrderStatus.CANCELLED);
    Order saved = orders.save(order);
    rollingService.pruneCustomerStopsIfNoPendingOrders(customerId, day);

    OrderResponse dto = toDto(saved);
    if (previousHelper != null) {
      notifyHelperCancelled(dto, previousHelper);
    }
    return dto;
  }

  @Transactional
  public VisitResponse deliver(Long id, DeliverOrderRequest req) {
    Order order = orders.findById(id).orElseThrow(() -> ApiException.notFound("Order not found"));
    if (order.getStatus() == OrderStatus.CANCELLED) {
      throw ApiException.badRequest("Order cancelled");
    }
    if (order.getHelperId() == null) {
      throw ApiException.badRequest("Assign a helper before marking delivered");
    }
    CreateVisitRequest visitReq = new CreateVisitRequest(
        order.getCustomerId(),
        order.getHelperId(),
        req.visitAt() != null ? req.visitAt() : Instant.now(),
        req.lines(),
        req.amountPaid(),
        req.paymentMode(),
        req.remarks(),
        "order-" + id);
    VisitResponse visit = visitService.create(visitReq);
    order.setStatus(OrderStatus.DELIVERED);
    orders.save(order);
    return visit;
  }

  /** Today or later (Asia/Kolkata calendar day) — past schedule dates are not allowed. */
  private void requireScheduledNotPast(Instant scheduledAt) {
    if (scheduledAt == null) {
      throw ApiException.badRequest("Order date & time is required");
    }
    Instant startOfToday = LocalDate.now(ZONE).atStartOfDay(ZONE).toInstant();
    if (scheduledAt.isBefore(startOfToday)) {
      throw ApiException.badRequest("Order date cannot be in the past · pick today or a future date");
    }
  }

  private boolean isScheduledToday(Instant scheduledAt) {
    if (scheduledAt == null) return false;
    LocalDate day = scheduledAt.atZone(ZONE).toLocalDate();
    return day.equals(LocalDate.now(ZONE));
  }

  private BigDecimal normalizeAdvanceAmount(BigDecimal raw) {
    BigDecimal advance = raw == null ? BigDecimal.ZERO : raw;
    if (advance.compareTo(BigDecimal.ZERO) < 0) {
      throw ApiException.badRequest("Advance paid cannot be negative");
    }
    MoneyLimits.requireInRange(advance, "Advance paid");
    return advance;
  }

  private PaymentMode requireAdvanceMode(BigDecimal advance, PaymentMode mode) {
    if (advance.compareTo(BigDecimal.ZERO) <= 0) return null;
    if (mode == null || mode == PaymentMode.CREDIT) {
      throw ApiException.badRequest("Choose Cash, UPI, or Bank for advance payment");
    }
    return mode;
  }

  private void postAdvanceVisit(Order order, BigDecimal amount, PaymentMode mode, String clientRequestId) {
    if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0 || mode == null) return;
    visitService.create(new CreateVisitRequest(
        order.getCustomerId(),
        order.getHelperId(),
        Instant.now(),
        List.of(),
        amount,
        mode,
        "Advance for order #" + order.getId(),
        clientRequestId));
  }

  private void applyLines(Order order, List<OrderLineRequest> lineReqs) {
    if (lineReqs == null) return;
    for (OrderLineRequest lineReq : lineReqs) {
      products.findById(lineReq.productId())
          .orElseThrow(() -> ApiException.notFound("Product not found"));
      OrderLine line = new OrderLine();
      line.setProductId(lineReq.productId());
      line.setQty(lineReq.qty());
      order.addLine(line);
    }
  }

  private void notifyHelper(OrderResponse dto) {
    if (dto.helperId() == null) return;
    try {
      OrderCreatedEvent event =
          new OrderCreatedEvent(
              "ORDER_CREATED",
              dto.id(),
              dto.customerId(),
              dto.customerName(),
              dto.customerAvatarPath(),
              dto.scheduledAt(),
              dto.deliveryAddress(),
              dto.mapLink(),
              dto.createdAt(),
              dto.lines() == null ? List.of() : dto.lines());
      messaging.convertAndSend("/topic/helpers/" + dto.helperId() + "/orders", event);
      fcmPush.sendNewOrder(dto);
    } catch (Exception e) {
      // Assign/create must succeed even if STOMP/FCM notify fails.
      log.warn(
          "Order notify failed orderId={} helperId={}: {}",
          dto.id(),
          dto.helperId(),
          e.toString());
    }
  }

  private void notifyHelperCancelled(OrderResponse dto, Long helperId) {
    if (helperId == null) return;
    try {
      OrderCancelledEvent event =
          new OrderCancelledEvent(
              "ORDER_CANCELLED",
              dto.id(),
              dto.customerId(),
              dto.customerName(),
              dto.customerAvatarPath(),
              dto.scheduledAt(),
              dto.deliveryAddress(),
              Instant.now());
      messaging.convertAndSend("/topic/helpers/" + helperId + "/orders", event);
      fcmPush.sendOrderCancelled(dto, helperId);
    } catch (Exception e) {
      log.warn(
          "Order cancel notify failed orderId={} helperId={}: {}",
          dto.id(),
          helperId,
          e.toString());
    }
  }

  private List<OrderResponse> toDtoList(List<Order> list) {
    return toDtoList(list, true);
  }

  private List<OrderResponse> toDtoList(List<Order> list, boolean includeOutstanding) {
    if (list == null || list.isEmpty()) {
      return List.of();
    }

    Set<Long> customerIds = new HashSet<>();
    Set<Long> helperIds = new HashSet<>();
    Set<Long> productIds = new HashSet<>();
    for (Order o : list) {
      if (o.getCustomerId() != null) customerIds.add(o.getCustomerId());
      if (o.getHelperId() != null) helperIds.add(o.getHelperId());
      for (OrderLine line : o.getLines()) {
        if (line.getProductId() != null) productIds.add(line.getProductId());
      }
    }

    Map<Long, Customer> customerById = indexById(customers.findAllById(customerIds), Customer::getId);
    Map<Long, User> helperById = indexById(users.findAllById(helperIds), User::getId);
    Map<Long, Product> productById = indexById(products.findAllById(productIds), Product::getId);
    Map<Long, BigDecimal> dueByCustomer =
        includeOutstanding ? sumDueByCustomer(customerIds) : Map.of();

    return list.stream()
        .map(o -> toDto(o, customerById, helperById, productById, dueByCustomer))
        .toList();
  }

  private OrderResponse toDto(Order o) {
    return toDtoList(List.of(o)).get(0);
  }

  private OrderResponse toDto(
      Order o,
      Map<Long, Customer> customerById,
      Map<Long, User> helperById,
      Map<Long, Product> productById,
      Map<Long, BigDecimal> dueByCustomer) {
    Customer customer = customerById.get(o.getCustomerId());
    User helper = o.getHelperId() == null ? null : helperById.get(o.getHelperId());
    List<OrderLineResponse> lines = o.getLines().stream()
        .map(l -> {
          Product product = productById.get(l.getProductId());
          String name = product != null ? product.getName() : "?";
          String imagePath = product != null ? product.getImagePath() : null;
          return new OrderLineResponse(l.getProductId(), name, l.getQty(), imagePath);
        })
        .toList();
    return new OrderResponse(
        o.getId(),
        o.getCustomerId(),
        customer != null ? customer.getName() : "",
        customer != null ? customer.getPhone() : null,
        customer != null ? customer.getCityArea() : null,
        customer != null ? customer.getCardNo() : null,
        customer != null ? customer.getAvatarPath() : null,
        dueByCustomer.getOrDefault(o.getCustomerId(), BigDecimal.ZERO),
        o.getHelperId(),
        helper != null ? helper.getName() : null,
        helper != null ? helper.getAvatarPath() : null,
        o.getScheduledAt(),
        o.getDeliveryAddress(),
        o.getMapLink(),
        o.getAdvancePaid() == null ? BigDecimal.ZERO : o.getAdvancePaid(),
        o.getAdvancePaymentMode(),
        o.getPriority() == null ? OrderPriority.NORMAL : o.getPriority(),
        o.getExpectedHours(),
        o.getNotes(),
        o.getStatus(),
        o.getCreatedAt(),
        lines);
  }

  private Map<Long, BigDecimal> sumDueByCustomer(Collection<Long> customerIds) {
    Map<Long, BigDecimal> dues = new HashMap<>();
    if (customerIds == null || customerIds.isEmpty()) {
      return dues;
    }
    for (Object[] row : visits.sumBalanceGroupedByCustomer(customerIds)) {
      Long customerId = (Long) row[0];
      BigDecimal balance = row[1] instanceof BigDecimal
          ? (BigDecimal) row[1]
          : BigDecimal.valueOf(((Number) row[1]).doubleValue());
      dues.put(customerId, balance);
    }
    return dues;
  }

  private static String blankToNull(String s) {
    if (s == null) return null;
    String t = s.trim();
    return t.isEmpty() ? null : t;
  }

  private static <T> Map<Long, T> indexById(Iterable<T> items, Function<T, Long> idFn) {
    Map<Long, T> map = new HashMap<>();
    for (T item : items) {
      map.put(idFn.apply(item), item);
    }
    return map;
  }
}
