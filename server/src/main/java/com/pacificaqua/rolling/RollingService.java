package com.pacificaqua.rolling;

import com.pacificaqua.auth.SecurityUtils;
import com.pacificaqua.auth.UserPrincipal;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.common.TextSanitizer;
import com.pacificaqua.domain.*;
import com.pacificaqua.domain.enums.OrderStatus;
import com.pacificaqua.domain.enums.RollingSessionStatus;
import com.pacificaqua.domain.enums.RollingType;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.repo.*;
import com.pacificaqua.rolling.RollingDtos.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RollingService {
  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

  private final RollingRepository rollings;
  private final RollingStopRepository stops;
  private final RollingCrewRepository crews;
  private final RollingSessionRepository sessions;
  private final CustomerDailyLineRepository dailyLines;
  private final CustomerRepository customers;
  private final UserRepository users;
  private final ProductRepository products;
  private final OrderRepository orders;
  private final VisitRepository visits;

  public RollingService(
      RollingRepository rollings,
      RollingStopRepository stops,
      RollingCrewRepository crews,
      RollingSessionRepository sessions,
      CustomerDailyLineRepository dailyLines,
      CustomerRepository customers,
      UserRepository users,
      ProductRepository products,
      OrderRepository orders,
      VisitRepository visits) {
    this.rollings = rollings;
    this.stops = stops;
    this.crews = crews;
    this.sessions = sessions;
    this.dailyLines = dailyLines;
    this.customers = customers;
    this.users = users;
    this.products = products;
    this.orders = orders;
    this.visits = visits;
  }

  private LocalDate today() {
    return LocalDate.now(ZONE);
  }

  @Transactional(readOnly = true)
  public List<RollingSummaryResponse> list() {
    requireDeskOrField();
    LocalDate day = today();
    List<Rolling> active = rollings.findByActiveTrueOrderByNameAsc();
    if (active.isEmpty()) return List.of();

    List<Long> ids = active.stream().map(Rolling::getId).toList();
    Map<Long, List<RollingStop>> stopsByRolling = new HashMap<>();
    for (RollingStop s : stops.findByRollingIdInOrderByRollingIdAscSortOrderAscIdAsc(ids)) {
      stopsByRolling.computeIfAbsent(s.getRollingId(), k -> new ArrayList<>()).add(s);
    }

    Map<Long, Set<Long>> visitedByRolling = new HashMap<>();
    Instant from = day.atStartOfDay(ZONE).toInstant();
    Instant to = day.plusDays(1).atStartOfDay(ZONE).toInstant();
    for (Object[] row : visits.findVisitedCustomerIdsForRollings(ids, from, to)) {
      if (row[0] == null || row[1] == null) continue;
      Long rid = ((Number) row[0]).longValue();
      Long cid = ((Number) row[1]).longValue();
      visitedByRolling.computeIfAbsent(rid, k -> new HashSet<>()).add(cid);
    }

    Map<Long, RollingSession> sessionByRolling = new HashMap<>();
    for (RollingSession s : sessions.findByRollingIdInAndSessionDate(ids, day)) {
      sessionByRolling.put(s.getRollingId(), s);
    }

    Map<Long, List<RollingCrew>> crewsByRolling = new HashMap<>();
    for (RollingCrew c : crews.findCrewCandidatesForRollings(ids, day)) {
      crewsByRolling.computeIfAbsent(c.getRollingId(), k -> new ArrayList<>()).add(c);
    }

    Set<Long> userIds = new HashSet<>();
    Map<Long, RollingCrew> resolvedCrew = new HashMap<>();
    for (Long rid : ids) {
      RollingCrew crew = resolveCrewPreference(crewsByRolling.getOrDefault(rid, List.of()), day);
      if (crew != null) {
        resolvedCrew.put(rid, crew);
        if (crew.getDriverUserId() != null) userIds.add(crew.getDriverUserId());
        if (crew.getHelperUserId() != null) userIds.add(crew.getHelperUserId());
      }
    }
    Map<Long, String> userNames = new HashMap<>();
    if (!userIds.isEmpty()) {
      for (User u : users.findAllById(userIds)) {
        userNames.put(u.getId(), u.getName());
      }
    }

    List<RollingSummaryResponse> out = new ArrayList<>(active.size());
    for (Rolling r : active) {
      List<RollingStop> queue = stopsByRolling.getOrDefault(r.getId(), List.of());
      Set<Long> visited = visitedByRolling.getOrDefault(r.getId(), Set.of());
      int done = (int) queue.stream().filter(s -> visited.contains(s.getCustomerId())).count();
      RollingSession session = sessionByRolling.get(r.getId());
      RollingCrew crew = resolvedCrew.get(r.getId());
      CrewResponse crewDto =
          crew == null
              ? new CrewResponse(null, null, null, null)
              : new CrewResponse(
                  crew.getDriverUserId(),
                  userNames.get(crew.getDriverUserId()),
                  crew.getHelperUserId(),
                  crew.getHelperUserId() == null ? null : userNames.get(crew.getHelperUserId()));
      out.add(
          new RollingSummaryResponse(
              r.getId(),
              r.getName(),
              r.getType(),
              r.isRepeatDaily(),
              r.getForDate(),
              r.isActive(),
              crewDto,
              queue.size(),
              done,
              queue.size() - done,
              session == null ? null : session.getStatus().name()));
    }
    return out;
  }

  @Transactional(readOnly = true)
  public RollingDetailResponse get(Long id) {
    requireDeskOrField();
    Rolling r = requireRolling(id);
    assertCanView(r);
    return toDetail(r, today());
  }

  @Transactional
  public RollingDetailResponse create(UpsertRollingRequest req) {
    requireDesk();
    Rolling r = new Rolling();
    applyRollingFields(r, req);
    assertUniqueName(r.getName(), null);
    r = rollings.save(r);
    if (req.crew() != null) {
      saveCrew(r.getId(), null, req.crew());
    } else if (r.getType() == RollingType.STANDARD_DAILY || r.getType() == RollingType.NEW_ORDERS) {
      throw ApiException.badRequest("Driver is required");
    }
    if (r.getType() == RollingType.NEW_ORDERS) {
      populateLeftoverStops(r);
    } else if (req.stops() != null) {
      replaceStops(r.getId(), req.stops());
    }
    return toDetail(r, today());
  }

  @Transactional
  public RollingDetailResponse update(Long id, UpsertRollingRequest req) {
    requireDesk();
    Rolling r = requireRolling(id);
    applyRollingFields(r, req);
    assertUniqueName(r.getName(), id);
    rollings.save(r);
    if (req.crew() != null) {
      saveCrew(r.getId(), r.getType() == RollingType.NEW_ORDERS ? r.getForDate() : null, req.crew());
    }
    if (req.stops() != null) {
      replaceStops(r.getId(), req.stops());
    }
    return toDetail(r, today());
  }

  @Transactional
  public void delete(Long id) {
    requireDesk();
    Rolling r = requireRolling(id);
    if (!r.isActive()) {
      return;
    }
    if (sessions
        .findFirstByRollingIdAndStatusOrderByStartedAtDesc(id, RollingSessionStatus.LOADED)
        .isPresent()) {
      throw ApiException.conflict("Close today’s van session before deleting this rolling");
    }
    r.setActive(false);
    rollings.save(r);
  }

  @Transactional
  public RollingDetailResponse refreshLeftoverOrders(Long id) {
    requireDesk();
    Rolling r = requireRolling(id);
    if (r.getType() != RollingType.NEW_ORDERS) {
      throw ApiException.badRequest("Only New Orders Rolling can refresh leftover orders");
    }
    stops.deleteByRollingId(r.getId());
    populateLeftoverStops(r);
    return toDetail(r, today());
  }

  @Transactional
  public RollingDetailResponse reorderStops(Long id, ReorderStopsRequest req) {
    requireDesk();
    Rolling r = requireRolling(id);
    List<RollingStop> existing = stops.findByRollingIdOrderBySortOrderAscIdAsc(id);
    Map<Long, RollingStop> byId = existing.stream().collect(Collectors.toMap(RollingStop::getId, s -> s));
    int i = 0;
    for (Long stopId : req.stopIdsInOrder()) {
      RollingStop s = byId.get(stopId);
      if (s == null) throw ApiException.badRequest("Unknown stop id " + stopId);
      s.setSortOrder(i++);
    }
    return toDetail(r, today());
  }

  /**
   * Insert or move a customer among still-to-visit stops. Completed (visited today) stays locked
   * at the front of the queue.
   */
  @Transactional
  public RollingDetailResponse insertCustomerStop(
      Long rollingId, Long customerId, Integer activeInsertIndex) {
    requireDeskOrField();
    Rolling r = requireRolling(rollingId);
    if (!r.isActive()) {
      throw ApiException.badRequest("Rolling is inactive");
    }
    UserPrincipal me = SecurityUtils.requireUser();
    if (me.getRole() == UserRole.HELPER) {
      assertCrewMember(r, me.getId());
    }
    customers.findById(customerId).orElseThrow(() -> ApiException.notFound("Customer not found"));

    LocalDate day = today();
    Set<Long> visited = visitedCustomerIds(rollingId, day);
    if (visited.contains(customerId)) {
      throw ApiException.badRequest("Customer already visited on this rolling today");
    }

    List<RollingStop> all = stops.findByRollingIdOrderBySortOrderAscIdAsc(rollingId);
    List<RollingStop> done = new ArrayList<>();
    List<RollingStop> active = new ArrayList<>();
    RollingStop existing = null;
    for (RollingStop s : all) {
      if (Objects.equals(s.getCustomerId(), customerId)) {
        existing = s;
        continue;
      }
      if (visited.contains(s.getCustomerId())) {
        done.add(s);
      } else {
        active.add(s);
      }
    }

    RollingStop target = existing;
    if (target == null) {
      target = new RollingStop();
      target.setRollingId(rollingId);
      target.setCustomerId(customerId);
    }

    int idx =
        activeInsertIndex == null
            ? active.size()
            : Math.max(0, Math.min(active.size(), activeInsertIndex));
    active.add(idx, target);

    int i = 0;
    for (RollingStop s : done) {
      s.setSortOrder(i++);
      stops.save(s);
    }
    for (RollingStop s : active) {
      s.setSortOrder(i++);
      stops.save(s);
    }
    return toDetail(r, day);
  }

  /**
   * After an order is cancelled: if the customer has no other pending/delayed orders that day,
   * remove their stops from active rollings and renumber queues.
   */
  @Transactional
  public int pruneCustomerStopsIfNoPendingOrders(Long customerId, LocalDate day) {
    if (customerId == null || day == null) return 0;
    Instant from = day.atStartOfDay(ZONE).toInstant();
    Instant to = day.plusDays(1).atStartOfDay(ZONE).toInstant();
    List<Order> remaining = new ArrayList<>();
    remaining.addAll(orders.search(OrderStatus.PENDING, null, customerId, false, from, to));
    remaining.addAll(orders.search(OrderStatus.DELAYED, null, customerId, false, from, to));
    if (!remaining.isEmpty()) {
      return 0;
    }

    List<RollingStop> toRemove = stops.findActiveStopsForCustomer(customerId);
    if (toRemove.isEmpty()) return 0;

    Set<Long> rollingIds = new LinkedHashSet<>();
    for (RollingStop s : toRemove) {
      rollingIds.add(s.getRollingId());
      stops.delete(s);
    }
    for (Long rollingId : rollingIds) {
      List<RollingStop> queue = stops.findByRollingIdOrderBySortOrderAscIdAsc(rollingId);
      int i = 0;
      for (RollingStop s : queue) {
        s.setSortOrder(i++);
        stops.save(s);
      }
    }
    return toRemove.size();
  }

  @Transactional
  public SessionResponse loadSession(Long rollingId, LoadSessionRequest req) {
    UserPrincipal me = SecurityUtils.requireUser();
    Rolling r = requireRolling(rollingId);
    assertCrewMember(r, me.getId());
    LocalDate day = req.sessionDate() != null ? req.sessionDate() : today();
    RollingSession session =
        sessions
            .findByRollingIdAndSessionDate(rollingId, day)
            .orElseGet(
                () -> {
                  RollingSession s = new RollingSession();
                  s.setRollingId(rollingId);
                  s.setSessionDate(day);
                  s.setStatus(RollingSessionStatus.LOADED);
                  s.setStartedAt(Instant.now());
                  return s;
                });
    boolean reopeningClosed = session.getStatus() == RollingSessionStatus.CLOSED;
    if (reopeningClosed) {
      // Fresh trip after plant return — stock was already reconciled on close.
      session.setClosedAt(null);
      session.setStatus(RollingSessionStatus.LOADED);
      session.setStartedAt(Instant.now());
      session.setLoadLockUserId(null);
      session.setLoadLockHeldAt(null);
    } else {
      assertCanEditLoad(session, me.getId());
      Map<Long, Integer> previousLifted = new HashMap<>();
      for (RollingSessionLine existing : session.getLines()) {
        previousLifted.merge(existing.getProductId(), existing.getQtyLifted(), Integer::sum);
      }
      Set<Long> restoreIds = new HashSet<>(previousLifted.keySet());
      Map<Long, Product> restoreProducts = loadProductsById(restoreIds);
      // Put previous lift back so re-load can re-validate against plant stock.
      for (Map.Entry<Long, Integer> e : previousLifted.entrySet()) {
        if (e.getValue() <= 0) continue;
        Product p = restoreProducts.get(e.getKey());
        if (p != null) {
          p.setStock((p.getStock() == null ? 0 : p.getStock()) + e.getValue());
        }
      }
    }

    Map<Long, Integer> newLifted = new LinkedHashMap<>();
    for (SessionLineRequest line : req.lines()) {
      if (line.qtyLifted() == null || line.qtyLifted() < 0) {
        throw ApiException.badRequest("qtyLifted must be >= 0");
      }
      if (line.qtyLifted() == 0) continue;
      newLifted.merge(line.productId(), line.qtyLifted(), Integer::sum);
    }
    if (newLifted.isEmpty()) {
      throw ApiException.badRequest("Add at least one product qty");
    }
    Map<Long, Product> productById = loadProductsById(newLifted.keySet());
    for (Map.Entry<Long, Integer> e : newLifted.entrySet()) {
      Product product = productById.get(e.getKey());
      if (product == null) throw ApiException.notFound("Product not found");
      int left = product.getStock() == null ? 0 : Math.max(0, product.getStock());
      if (e.getValue() > left) {
        throw ApiException.badRequest(
            left <= 0
                ? product.getName() + " is out of stock at plant"
                : "Only " + left + " " + product.getName() + " in plant stock");
      }
    }

    // Replace lines: flush deletes first so uq_rsl_product (session_id, product_id) is free.
    session.getLines().clear();
    if (session.getId() != null) {
      sessions.saveAndFlush(session);
    }
    for (SessionLineRequest line : req.lines()) {
      if (line.qtyLifted() == null || line.qtyLifted() <= 0) continue;
      Product product = productById.get(line.productId());
      if (product == null) throw ApiException.notFound("Product not found");
      RollingSessionLine l = new RollingSessionLine();
      l.setProductId(line.productId());
      l.setQtyLifted(line.qtyLifted());
      l.setQtyDelivered(line.qtyDelivered() == null ? 0 : line.qtyDelivered());
      l.setQtyReturnedFull(line.qtyReturnedFull() == null ? 0 : line.qtyReturnedFull());
      l.setQtyEmpties(line.qtyEmpties() == null ? 0 : line.qtyEmpties());
      l.setVarianceNote(line.varianceNote());
      session.addLine(l);
      product.setStock(Math.max(0, (product.getStock() == null ? 0 : product.getStock()) - line.qtyLifted()));
    }
    session.setNotes(req.notes());
    session.setLoadLockUserId(me.getId());
    session.setLoadLockHeldAt(Instant.now());
    session.setStatus(RollingSessionStatus.LOADED);
    if (session.getStartedAt() == null) {
      session.setStartedAt(Instant.now());
    }
    return toSession(sessions.save(session));
  }

  @Transactional
  public SessionResponse acquireLoadLock(Long sessionId) {
    UserPrincipal me = SecurityUtils.requireUser();
    RollingSession session = requireSession(sessionId);
    assertCrewMember(requireRolling(session.getRollingId()), me.getId());
    if (session.getStatus() == RollingSessionStatus.CLOSED) {
      throw ApiException.conflict("Session closed");
    }
    Long holder = session.getLoadLockUserId();
    if (holder != null && !holder.equals(me.getId())) {
      String name = users.findById(holder).map(User::getName).orElse("Partner");
      throw ApiException.conflict(name + " is editing van load");
    }
    session.setLoadLockUserId(me.getId());
    session.setLoadLockHeldAt(Instant.now());
    return toSession(sessions.save(session));
  }

  @Transactional
  public SessionResponse releaseLoadLock(Long sessionId) {
    UserPrincipal me = SecurityUtils.requireUser();
    RollingSession session = requireSession(sessionId);
    assertCrewMember(requireRolling(session.getRollingId()), me.getId());
    if (session.getLoadLockUserId() != null && !session.getLoadLockUserId().equals(me.getId())) {
      throw ApiException.forbidden("Only the lock holder can release");
    }
    session.setLoadLockUserId(null);
    session.setLoadLockHeldAt(null);
    return toSession(sessions.save(session));
  }

  @Transactional
  public SessionResponse closeSession(Long sessionId, CloseSessionRequest req) {
    UserPrincipal me = SecurityUtils.requireUser();
    RollingSession session = requireSession(sessionId);
    assertCrewMember(requireRolling(session.getRollingId()), me.getId());
    if (session.getStatus() == RollingSessionStatus.CLOSED) {
      throw ApiException.conflict("Already closed");
    }
    Map<Long, RollingSessionLine> byProduct =
        session.getLines().stream().collect(Collectors.toMap(RollingSessionLine::getProductId, l -> l, (a, b) -> a));
    for (SessionLineRequest line : req.lines()) {
      RollingSessionLine l = byProduct.get(line.productId());
      if (l == null) {
        l = new RollingSessionLine();
        l.setProductId(line.productId());
        l.setQtyLifted(line.qtyLifted() == null ? 0 : line.qtyLifted());
        session.addLine(l);
      }
      if (line.qtyReturnedFull() != null) l.setQtyReturnedFull(line.qtyReturnedFull());
      if (line.qtyEmpties() != null) l.setQtyEmpties(line.qtyEmpties());
      if (line.qtyDelivered() != null) l.setQtyDelivered(line.qtyDelivered());
      l.setVarianceNote(line.varianceNote());
    }
    for (RollingSessionLine l : session.getLines()) {
      int returned = l.getQtyReturnedFull();
      if (returned <= 0) continue;
      products
          .findById(l.getProductId())
          .ifPresent(
              product ->
                  product.setStock(
                      (product.getStock() == null ? 0 : product.getStock()) + returned));
    }
    session.setNotes(req.notes());
    session.setStatus(RollingSessionStatus.CLOSED);
    session.setClosedAt(Instant.now());
    session.setLoadLockUserId(null);
    session.setLoadLockHeldAt(null);
    return toSession(sessions.save(session));
  }

  /**
   * Open LOADED van session for a crew member, if any.
   * Must match {@link #nextStopForMe()} so the field app can sell against the same
   * session it shows as loaded (not only a same-calendar-day session_date row).
   */
  @Transactional(readOnly = true)
  public Optional<RollingSession> findOpenSessionForUser(Long userId) {
    return findAssignedRollingIdForUser(userId)
        .flatMap(
            rid ->
                sessions.findFirstByRollingIdAndStatusOrderByStartedAtDesc(
                    rid, RollingSessionStatus.LOADED));
  }

  /**
   * Active rolling the user is crewed on today (driver/helper), if any. Used to stamp visits so
   * queue progress advances even when the van is still a legacy plant trip.
   */
  @Transactional(readOnly = true)
  public Optional<Long> findAssignedRollingIdForUser(Long userId) {
    LocalDate day = today();
    List<RollingCrew> mine = crews.findByUserForDay(userId, day);
    if (mine.isEmpty()) return Optional.empty();
    RollingCrew crew = resolveCrewPreference(mine, day);
    if (crew == null) return Optional.empty();
    Rolling rolling = rollings.findById(crew.getRollingId()).orElse(null);
    if (rolling == null || !rolling.isActive()) return Optional.empty();
    return Optional.of(rolling.getId());
  }

  @Transactional(readOnly = true)
  public Optional<NextStopResponse> nextStopForMe() {
    UserPrincipal me = SecurityUtils.requireUser();
    LocalDate day = today();
    List<RollingCrew> mine = crews.findByUserForDay(me.getId(), day);
    if (mine.isEmpty()) return Optional.empty();
    RollingCrew crew = resolveCrewPreference(mine, day);
    Rolling r = requireRolling(crew.getRollingId());
    if (!r.isActive()) return Optional.empty();
    assertCanView(r);
    RollingSession open =
        sessions.findFirstByRollingIdAndStatusOrderByStartedAtDesc(r.getId(), RollingSessionStatus.LOADED).orElse(null);
    List<RollingStop> queue = stops.findByRollingIdOrderBySortOrderAscIdAsc(r.getId());
    Set<Long> visited = visitedCustomerIds(r.getId(), day);
    RollingStop next = null;
    for (RollingStop s : queue) {
      if (!visited.contains(s.getCustomerId())) {
        next = s;
        break;
      }
    }
    if (next == null) {
      return Optional.of(
          new NextStopResponse(
              r.getId(),
              r.getName(),
              null,
              0,
              0,
              queue.size(),
              null,
              null,
              null,
              List.of(),
              open == null ? null : toSession(open)));
    }
    int remaining = (int) queue.stream().filter(s -> !visited.contains(s.getCustomerId())).count();
    Customer c =
        customers.findById(next.getCustomerId()).orElseThrow(() -> ApiException.notFound("Customer not found"));
    List<DailyLineResponse> products = effectiveProducts(c.getId(), day);
    return Optional.of(
        new NextStopResponse(
            r.getId(),
            r.getName(),
            next.getId(),
            next.getSortOrder(),
            remaining,
            queue.size(),
            c.getId(),
            c.getName(),
            c.getPhone(),
            products,
            open == null ? null : toSession(open)));
  }

  @Transactional
  public List<DailyLineResponse> setCustomerDailyLines(Long customerId, SetDailyLinesRequest req) {
    requireDesk();
    customers.findById(customerId).orElseThrow(() -> ApiException.notFound("Customer not found"));
    dailyLines.deleteByCustomerId(customerId);
    if (req.lines() != null) {
      for (DailyLineRequest line : req.lines()) {
        if (line.qty() == null || line.qty() <= 0) continue;
        products.findById(line.productId()).orElseThrow(() -> ApiException.notFound("Product not found"));
        CustomerDailyLine d = new CustomerDailyLine();
        d.setCustomerId(customerId);
        d.setProductId(line.productId());
        d.setQty(line.qty());
        dailyLines.save(d);
      }
    }
    return standingDaily(customerId);
  }

  @Transactional(readOnly = true)
  public List<DailyLineResponse> getCustomerDailyLines(Long customerId) {
    requireDeskOrField();
    customers.findById(customerId).orElseThrow(() -> ApiException.notFound("Customer not found"));
    return standingDaily(customerId);
  }

  /** Effective products for a stop on a date = standing daily + pending order lines (auto-merge). */
  @Transactional(readOnly = true)
  public List<DailyLineResponse> effectiveProducts(Long customerId, LocalDate day) {
    Map<Long, Integer> qty = new LinkedHashMap<>();
    for (CustomerDailyLine d : dailyLines.findByCustomerIdOrderByIdAsc(customerId)) {
      qty.merge(d.getProductId(), d.getQty(), Integer::sum);
    }
    Instant from = day.atStartOfDay(ZONE).toInstant();
    Instant to = day.plusDays(1).atStartOfDay(ZONE).toInstant();
    List<Order> dayOrders =
        orders.search(OrderStatus.PENDING, null, customerId, false, from, to);
    dayOrders.addAll(orders.search(OrderStatus.DELAYED, null, customerId, false, from, to));
    for (Order o : dayOrders) {
      if (o.getLines() == null) continue;
      for (OrderLine ol : o.getLines()) {
        qty.merge(ol.getProductId(), ol.getQty(), Integer::sum);
      }
    }
    Map<Long, String> names = productNamesById(qty.keySet());
    return qty.entrySet().stream()
        .map(e -> new DailyLineResponse(e.getKey(), names.getOrDefault(e.getKey(), "#" + e.getKey()), e.getValue()))
        .toList();
  }

  private void populateLeftoverStops(Rolling r) {
    LocalDate day = r.getForDate() != null ? r.getForDate() : today();
    Set<Long> onStandard = new HashSet<>(stops.findCustomerIdsOnActiveStandardDaily());
    Instant from = day.atStartOfDay(ZONE).toInstant();
    Instant to = day.plusDays(1).atStartOfDay(ZONE).toInstant();
    List<Order> pending = new ArrayList<>();
    pending.addAll(orders.search(OrderStatus.PENDING, null, null, false, from, to));
    pending.addAll(orders.search(OrderStatus.DELAYED, null, null, false, from, to));
    LinkedHashSet<Long> customerIds = new LinkedHashSet<>();
    for (Order o : pending) {
      if (!onStandard.contains(o.getCustomerId())) {
        customerIds.add(o.getCustomerId());
      }
    }
    int i = 0;
    for (Long customerId : customerIds) {
      RollingStop s = new RollingStop();
      s.setRollingId(r.getId());
      s.setCustomerId(customerId);
      s.setSortOrder(i++);
      stops.save(s);
    }
  }

  private void replaceStops(Long rollingId, List<StopRequest> reqStops) {
    stops.deleteByRollingId(rollingId);
    if (reqStops == null || reqStops.isEmpty()) return;
    LinkedHashSet<Long> seen = new LinkedHashSet<>();
    int i = 0;
    for (StopRequest sr : reqStops) {
      if (sr.customerId() == null || !seen.add(sr.customerId())) continue;
      customers.findById(sr.customerId()).orElseThrow(() -> ApiException.notFound("Customer not found"));
      RollingStop s = new RollingStop();
      s.setRollingId(rollingId);
      s.setCustomerId(sr.customerId());
      s.setSortOrder(sr.sortOrder() != null ? sr.sortOrder() : i);
      stops.save(s);
      i++;
    }
  }

  private void saveCrew(Long rollingId, LocalDate effectiveDate, CrewRequest crew) {
    if (crew.driverUserId() == null) {
      throw ApiException.badRequest("Driver is required");
    }
    User driver =
        users.findById(crew.driverUserId()).orElseThrow(() -> ApiException.notFound("Driver not found"));
    if (!driver.getRole().isFieldStaff()
        && driver.getRole() != UserRole.ADMIN
        && driver.getRole() != UserRole.SUPERADMIN) {
      throw ApiException.badRequest("Driver must be Field staff");
    }
    if (crew.helperUserId() != null) {
      if (crew.helperUserId().equals(crew.driverUserId())) {
        throw ApiException.badRequest("Helper must be different from driver");
      }
      users.findById(crew.helperUserId()).orElseThrow(() -> ApiException.notFound("Helper not found"));
    }
    RollingCrew row =
        effectiveDate == null
            ? crews.findByRollingIdAndEffectiveDateIsNull(rollingId).orElseGet(RollingCrew::new)
            : crews.findByRollingIdAndEffectiveDate(rollingId, effectiveDate).orElseGet(RollingCrew::new);
    row.setRollingId(rollingId);
    row.setEffectiveDate(effectiveDate);
    row.setDriverUserId(crew.driverUserId());
    row.setHelperUserId(crew.helperUserId());
    crews.save(row);
  }

  private void applyRollingFields(Rolling r, UpsertRollingRequest req) {
    r.setName(TextSanitizer.cleanRequired(req.name(), "Rolling name"));
    r.setType(req.type());
    if (req.type() == RollingType.STANDARD_DAILY) {
      r.setRepeatDaily(req.repeatDaily() == null || req.repeatDaily());
      r.setForDate(null);
    } else {
      r.setRepeatDaily(false);
      LocalDate forDate = req.forDate() != null ? req.forDate() : today();
      r.setForDate(forDate);
    }
    if (req.active() != null) r.setActive(req.active());
  }

  private void assertUniqueName(String name, Long excludeId) {
    boolean taken =
        excludeId == null
            ? rollings.existsByActiveTrueAndNameIgnoreCase(name)
            : rollings.existsByActiveTrueAndNameIgnoreCaseAndIdNot(name, excludeId);
    if (taken) {
      throw ApiException.conflict("Rolling name already in use");
    }
  }

  private Rolling requireRolling(Long id) {
    return rollings.findById(id).orElseThrow(() -> ApiException.notFound("Rolling not found"));
  }

  private RollingSession requireSession(Long id) {
    return sessions.findById(id).orElseThrow(() -> ApiException.notFound("Session not found"));
  }

  private void requireDesk() {
    UserPrincipal me = SecurityUtils.requireUser();
    if (me.getRole() == UserRole.HELPER) {
      throw ApiException.forbidden("Desk only");
    }
  }

  private void requireDeskOrField() {
    SecurityUtils.requireUser();
  }

  private void assertCanView(Rolling r) {
    UserPrincipal me = SecurityUtils.requireUser();
    if (me.getRole() != UserRole.HELPER) return;
    assertCrewMember(r, me.getId());
  }

  private void assertCrewMember(Rolling r, Long userId) {
    LocalDate day = r.getType() == RollingType.NEW_ORDERS && r.getForDate() != null ? r.getForDate() : today();
    RollingCrew crew = resolveCrew(r.getId(), day);
    if (crew == null
        || (!userId.equals(crew.getDriverUserId())
            && (crew.getHelperUserId() == null || !userId.equals(crew.getHelperUserId())))) {
      throw ApiException.forbidden("Not assigned to this rolling");
    }
  }

  private void assertCanEditLoad(RollingSession session, Long userId) {
    Long holder = session.getLoadLockUserId();
    if (holder != null && !holder.equals(userId)) {
      String name = users.findById(holder).map(User::getName).orElse("Partner");
      throw ApiException.conflict(name + " is editing van load");
    }
  }

  private RollingCrew resolveCrew(Long rollingId, LocalDate day) {
    List<RollingCrew> list = crews.findCrewCandidates(rollingId, day);
    return resolveCrewPreference(list, day);
  }

  private RollingCrew resolveCrewPreference(List<RollingCrew> list, LocalDate day) {
    return list.stream()
        .filter(c -> day.equals(c.getEffectiveDate()))
        .findFirst()
        .orElseGet(() -> list.stream().filter(c -> c.getEffectiveDate() == null).findFirst().orElse(null));
  }

  private Set<Long> visitedCustomerIds(Long rollingId, LocalDate day) {
    Instant from = day.atStartOfDay(ZONE).toInstant();
    Instant to = day.plusDays(1).atStartOfDay(ZONE).toInstant();
    return new HashSet<>(visits.findVisitedCustomerIdsForRolling(rollingId, from, to));
  }

  private List<DailyLineResponse> standingDaily(Long customerId) {
    Map<Long, String> names = new HashMap<>();
    List<CustomerDailyLine> lines = dailyLines.findByCustomerIdOrderByIdAsc(customerId);
    for (CustomerDailyLine d : lines) {
      products.findById(d.getProductId()).ifPresent(p -> names.put(p.getId(), p.getName()));
    }
    return lines.stream()
        .map(
            d ->
                new DailyLineResponse(
                    d.getProductId(), names.getOrDefault(d.getProductId(), "#" + d.getProductId()), d.getQty()))
        .toList();
  }

  private CrewResponse toCrew(Long rollingId, LocalDate day) {
    RollingCrew c = resolveCrew(rollingId, day);
    if (c == null) return new CrewResponse(null, null, null, null);
    String driverName = users.findById(c.getDriverUserId()).map(User::getName).orElse(null);
    String helperName =
        c.getHelperUserId() == null
            ? null
            : users.findById(c.getHelperUserId()).map(User::getName).orElse(null);
    return new CrewResponse(c.getDriverUserId(), driverName, c.getHelperUserId(), helperName);
  }

  private RollingSummaryResponse toSummary(Rolling r) {
    LocalDate day = today();
    List<RollingStop> queue = stops.findByRollingIdOrderBySortOrderAscIdAsc(r.getId());
    Set<Long> visited = visitedCustomerIds(r.getId(), day);
    int done = (int) queue.stream().filter(s -> visited.contains(s.getCustomerId())).count();
    RollingSession session = sessions.findByRollingIdAndSessionDate(r.getId(), day).orElse(null);
    return new RollingSummaryResponse(
        r.getId(),
        r.getName(),
        r.getType(),
        r.isRepeatDaily(),
        r.getForDate(),
        r.isActive(),
        toCrew(r.getId(), day),
        queue.size(),
        done,
        queue.size() - done,
        session == null ? null : session.getStatus().name());
  }

  private RollingDetailResponse toDetail(Rolling r, LocalDate day) {
    List<RollingStop> raw = stops.findByRollingIdOrderBySortOrderAscIdAsc(r.getId());
    Set<Long> visited = visitedCustomerIds(r.getId(), day);
    Set<Long> customerIds = new LinkedHashSet<>();
    for (RollingStop s : raw) {
      if (s.getCustomerId() != null) customerIds.add(s.getCustomerId());
    }

    Map<Long, Customer> customerById = new HashMap<>();
    for (Customer c : customers.findAllById(customerIds)) customerById.put(c.getId(), c);

    Map<Long, List<CustomerDailyLine>> dailyByCustomer = new HashMap<>();
    if (!customerIds.isEmpty()) {
      for (CustomerDailyLine d : dailyLines.findByCustomerIdInOrderByIdAsc(customerIds)) {
        dailyByCustomer.computeIfAbsent(d.getCustomerId(), k -> new ArrayList<>()).add(d);
      }
    }

    Instant from = day.atStartOfDay(ZONE).toInstant();
    Instant to = day.plusDays(1).atStartOfDay(ZONE).toInstant();
    Map<Long, List<Order>> ordersByCustomer = new HashMap<>();
    List<Order> dayOrders = new ArrayList<>();
    dayOrders.addAll(orders.search(OrderStatus.PENDING, null, null, false, from, to));
    dayOrders.addAll(orders.search(OrderStatus.DELAYED, null, null, false, from, to));
    for (Order o : dayOrders) {
      if (o.getCustomerId() == null || !customerIds.contains(o.getCustomerId())) continue;
      ordersByCustomer.computeIfAbsent(o.getCustomerId(), k -> new ArrayList<>()).add(o);
    }

    Set<Long> productIds = new HashSet<>();
    for (List<CustomerDailyLine> lines : dailyByCustomer.values()) {
      for (CustomerDailyLine d : lines) productIds.add(d.getProductId());
    }
    for (List<Order> list : ordersByCustomer.values()) {
      for (Order o : list) {
        if (o.getLines() == null) continue;
        for (OrderLine ol : o.getLines()) productIds.add(ol.getProductId());
      }
    }
    Map<Long, String> productNames = new HashMap<>();
    for (Product p : products.findAllById(productIds)) productNames.put(p.getId(), p.getName());

    List<StopResponse> stopDtos = new ArrayList<>(raw.size());
    for (RollingStop s : raw) {
      Customer c = customerById.get(s.getCustomerId());
      stopDtos.add(
          new StopResponse(
              s.getId(),
              s.getCustomerId(),
              c == null ? null : c.getName(),
              c == null ? null : c.getPhone(),
              c == null ? null : c.getAvatarPath(),
              c == null ? null : c.getCityArea(),
              c == null ? null : c.getCardNo(),
              s.getSortOrder(),
              standingDailyCached(dailyByCustomer.getOrDefault(s.getCustomerId(), List.of()), productNames),
              effectiveProductsCached(
                  dailyByCustomer.getOrDefault(s.getCustomerId(), List.of()),
                  ordersByCustomer.getOrDefault(s.getCustomerId(), List.of()),
                  productNames),
              visited.contains(s.getCustomerId())));
    }
    RollingSession session = sessions.findByRollingIdAndSessionDate(r.getId(), day).orElse(null);
    return new RollingDetailResponse(
        r.getId(),
        r.getName(),
        r.getType(),
        r.isRepeatDaily(),
        r.getForDate(),
        r.isActive(),
        toCrew(r.getId(), day),
        stopDtos,
        session == null ? null : toSession(session));
  }

  private List<DailyLineResponse> standingDailyCached(
      List<CustomerDailyLine> lines, Map<Long, String> productNames) {
    return lines.stream()
        .map(
            d ->
                new DailyLineResponse(
                    d.getProductId(),
                    productNames.getOrDefault(d.getProductId(), "#" + d.getProductId()),
                    d.getQty()))
        .toList();
  }

  private List<DailyLineResponse> effectiveProductsCached(
      List<CustomerDailyLine> standing,
      List<Order> dayOrders,
      Map<Long, String> productNames) {
    Map<Long, Integer> qty = new LinkedHashMap<>();
    for (CustomerDailyLine d : standing) {
      qty.merge(d.getProductId(), d.getQty(), Integer::sum);
    }
    for (Order o : dayOrders) {
      if (o.getLines() == null) continue;
      for (OrderLine ol : o.getLines()) {
        qty.merge(ol.getProductId(), ol.getQty(), Integer::sum);
      }
    }
    return qty.entrySet().stream()
        .map(
            e ->
                new DailyLineResponse(
                    e.getKey(),
                    productNames.getOrDefault(e.getKey(), "#" + e.getKey()),
                    e.getValue()))
        .toList();
  }

  private SessionResponse toSession(RollingSession s) {
    Set<Long> productIds = new HashSet<>();
    for (RollingSessionLine l : s.getLines()) {
      productIds.add(l.getProductId());
    }
    Map<Long, String> names = productNamesById(productIds);
    String lockName =
        s.getLoadLockUserId() == null
            ? null
            : users.findById(s.getLoadLockUserId()).map(User::getName).orElse(null);
    List<SessionLineResponse> lines =
        s.getLines().stream()
            .map(
                l ->
                    new SessionLineResponse(
                        l.getProductId(),
                        names.getOrDefault(l.getProductId(), "#" + l.getProductId()),
                        l.getQtyLifted(),
                        l.getQtyDelivered(),
                        l.getQtyReturnedFull(),
                        l.getQtyEmpties(),
                        l.getVarianceNote()))
            .toList();
    return new SessionResponse(
        s.getId(),
        s.getRollingId(),
        s.getSessionDate(),
        s.getStatus(),
        s.getStartedAt(),
        s.getClosedAt(),
        s.getNotes(),
        s.getLoadLockUserId(),
        lockName,
        s.getLoadLockHeldAt(),
        lines);
  }

  private Map<Long, Product> loadProductsById(Collection<Long> ids) {
    Map<Long, Product> map = new HashMap<>();
    if (ids == null || ids.isEmpty()) return map;
    for (Product p : products.findAllById(ids)) {
      map.put(p.getId(), p);
    }
    return map;
  }

  private Map<Long, String> productNamesById(Collection<Long> ids) {
    Map<Long, String> names = new HashMap<>();
    for (Product p : loadProductsById(ids).values()) {
      names.put(p.getId(), p.getName());
    }
    return names;
  }
}
