package com.pacificaqua.visit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pacificaqua.auth.SecurityUtils;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.common.MoneyLimits;
import com.pacificaqua.common.PageResponse;
import com.pacificaqua.domain.*;
import com.pacificaqua.domain.enums.PaymentMode;
import com.pacificaqua.domain.enums.PaymentStatus;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.VisitStatus;
import com.pacificaqua.domain.enums.PlantTripStatus;
import com.pacificaqua.domain.enums.RollingSessionStatus;
import com.pacificaqua.product.FifoInventoryService;
import com.pacificaqua.product.ProductRules;
import com.pacificaqua.repo.*;
import com.pacificaqua.rolling.RollingService;
import com.pacificaqua.visit.VisitDtos.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VisitService {
  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

  private final VisitRepository visits;
  private final PaymentRepository payments;
  private final CustomerRepository customers;
  private final ProductRepository products;
  private final UserRepository users;
  private final PlantTripRepository plantTrips;
  private final RollingSessionRepository rollingSessions;
  private final RollingService rollingService;
  private final VisitAuditRepository visitAudits;
  private final FifoInventoryService fifo;
  private final ObjectMapper objectMapper;

  @PersistenceContext
  private EntityManager em;

  public VisitService(
      VisitRepository visits,
      PaymentRepository payments,
      CustomerRepository customers,
      ProductRepository products,
      UserRepository users,
      PlantTripRepository plantTrips,
      RollingSessionRepository rollingSessions,
      RollingService rollingService,
      VisitAuditRepository visitAudits,
      FifoInventoryService fifo,
      ObjectMapper objectMapper) {
    this.visits = visits;
    this.payments = payments;
    this.customers = customers;
    this.products = products;
    this.users = users;
    this.plantTrips = plantTrips;
    this.rollingSessions = rollingSessions;
    this.rollingService = rollingService;
    this.visitAudits = visitAudits;
    this.fifo = fifo;
    this.objectMapper = objectMapper;
  }

  @Transactional(readOnly = true)
  public PageResponse<VisitResponse> list(
      String from,
      String to,
      String q,
      PaymentStatus status,
      String area,
      Long helperId,
      Long tripId,
      Long productId,
      int page,
      int size) {
    Instant fromTs = resolveRangeStart(from);
    Instant toTs = resolveRangeEndExclusive(to);
    Long scopedHelperId = helperId;
    var me = SecurityUtils.requireUser();
    if (me.getRole() == UserRole.HELPER) {
      scopedHelperId = me.getId();
    }
    String query = blank(q);
    if (query != null && query.startsWith("#")) {
      query = query.substring(1).trim();
      if (query.isEmpty()) query = null;
    }
    int pageNo = Math.max(page, 0);
    int pageSize = Math.min(Math.max(size, 1), 100);
    String areaFilter = blank(area);
    boolean simple = query == null && areaFilter == null && productId == null;
    PageRequest pageable = PageRequest.of(pageNo, pageSize);
    Page<Visit> result = simple
        ? visits.searchSimple(fromTs, toTs, status, scopedHelperId, tripId, pageable)
        : visits.search(
            fromTs,
            toTs,
            query,
            status,
            areaFilter,
            scopedHelperId,
            tripId,
            productId,
            pageable);
    List<Visit> content = hydrateLines(result.getContent());
    return new PageResponse<>(
        toDtoList(content),
        result.getNumber(),
        result.getSize(),
        result.getTotalElements(),
        result.getTotalPages());
  }

  /** Batch-fetch lines to avoid per-visit lazy selects. */
  private List<Visit> hydrateLines(List<Visit> pageContent) {
    if (pageContent == null || pageContent.isEmpty()) {
      return List.of();
    }
    List<Long> ids = pageContent.stream().map(Visit::getId).toList();
    Map<Long, Visit> withLines = new HashMap<>();
    for (Visit v : visits.findWithLinesByIdIn(ids)) {
      withLines.put(v.getId(), v);
    }
    List<Visit> ordered = new ArrayList<>(ids.size());
    for (Long id : ids) {
      Visit v = withLines.get(id);
      if (v != null) ordered.add(v);
    }
    return ordered;
  }

  /** Accepts YYYY-MM-DD or ISO date-time (e.g. 2026-11-30T00:00:00+05:30). */
  private Instant resolveRangeStart(String raw) {
    if (raw == null || raw.isBlank()) {
      return LocalDate.now(ZONE).withDayOfMonth(1).atStartOfDay(ZONE).toInstant();
    }
    String s = raw.trim();
    if (s.length() == 10) {
      return LocalDate.parse(s).atStartOfDay(ZONE).toInstant();
    }
    return parseInstant(s);
  }

  /**
   * Inclusive end bound → exclusive Instant for visitAt &lt; to.
   * Date-only → next day 00:00. Date-time (e.g. 23:59:59.999) → +1ms.
   */
  private Instant resolveRangeEndExclusive(String raw) {
    if (raw == null || raw.isBlank()) {
      return LocalDate.now(ZONE).plusDays(1).atStartOfDay(ZONE).toInstant();
    }
    String s = raw.trim();
    if (s.length() == 10) {
      return LocalDate.parse(s).plusDays(1).atStartOfDay(ZONE).toInstant();
    }
    return parseInstant(s).plusMillis(1);
  }

  private Instant parseInstant(String raw) {
    // Query strings turn '+' into space (e.g. "+05:30" → " 05:30")
    String s = raw.trim().replace(' ', '+');
    try {
      return Instant.parse(s);
    } catch (Exception ignored) {
      try {
        return java.time.OffsetDateTime.parse(s).toInstant();
      } catch (Exception ex) {
        throw ApiException.badRequest("Invalid date range: " + raw);
      }
    }
  }

  @Transactional
  public VisitResponse create(CreateVisitRequest req) {
    if (req.clientRequestId() != null && !req.clientRequestId().isBlank()) {
      var existing = visits.findByClientRequestId(req.clientRequestId().trim());
      if (existing.isPresent()) {
        return toDto(existing.get());
      }
    }
    customers.findById(req.customerId()).orElseThrow(() -> ApiException.notFound("Customer not found"));

    var me = SecurityUtils.requireUser();
    Long helperId = req.helperId();
    if (me.getRole() == UserRole.HELPER) {
      helperId = me.getId();
    } else if (helperId == null) {
      helperId = me.getId();
    }

    Visit visit = new Visit();
    visit.setVisitNo(nextVisitNo());
    visit.setCustomerId(req.customerId());
    visit.setHelperId(helperId);
    visit.setVisitAt(req.visitAt() != null ? req.visitAt() : Instant.now());
    visit.setPaymentMode(req.paymentMode());
    visit.setRemarks(req.remarks());
    visit.setClientRequestId(blank(req.clientRequestId()));
    visit.setCreatedBy(me.getId());
    visit.setUpdatedBy(visit.getCreatedBy());

    RollingSession openSession =
        rollingService.findOpenSessionForUser(helperId).orElse(null);
    PlantTrip openTrip = null;
    if (openSession != null) {
      visit.setRollingId(openSession.getRollingId());
      visit.setRollingSessionId(openSession.getId());
      openSession = rebuildRollingVanFromVisits(openSession);
    } else {
      openTrip =
          plantTrips
              .findFirstByHelperIdAndStatusOrderByStartedAtDesc(helperId, PlantTripStatus.LOADED)
              .orElse(null);
      if (openTrip != null) {
        visit.setPlantTripId(openTrip.getId());
        // Rebuild delivered from active visits so van stock reflects earlier drops on this trip
        openTrip = rebuildVanFromVisits(openTrip);
      }
      // Still on a rolling route (crew) but van loaded via legacy plant trip — stamp rolling so
      // next-stop / queue progress counts this visit.
      rollingService.findAssignedRollingIdForUser(helperId).ifPresent(visit::setRollingId);
    }

    List<LineRequest> lineReqs = req.lines() == null ? List.of() : req.lines();
    boolean anyGiven =
        lineReqs.stream().anyMatch(l -> l.qtyDiya() != null && l.qtyDiya() > 0);
    // Field helpers sell from van only — must have plant load first.
    if (me.getRole() == UserRole.HELPER && anyGiven && openTrip == null && openSession == null) {
      throw ApiException.badRequest("Load stock from plant before selling");
    }
    boolean fromVan = openTrip != null || openSession != null;

    BigDecimal total = BigDecimal.ZERO;
    Map<Long, Integer> reservedOnBill = new HashMap<>();
    for (LineRequest lineReq : lineReqs) {
      int qtyDiya = lineReq.qtyDiya() == null ? 0 : lineReq.qtyDiya();
      int qtyMila = lineReq.qtyMila() == null ? 0 : lineReq.qtyMila();
      if (qtyDiya < 0 || qtyMila < 0) {
        throw ApiException.badRequest("Quantities cannot be negative");
      }
      Product product = products.findById(lineReq.productId())
          .orElseThrow(() -> ApiException.notFound("Product not found: " + lineReq.productId()));
      if (qtyMila > 0 && !ProductRules.allowsEmptyReturn(product)) {
        throw ApiException.badRequest(
            "Empty return is only for jars · not allowed for " + product.getName());
      }
      if (!ProductRules.allowsEmptyReturn(product)) {
        qtyMila = 0;
      }
      // Empty-only OK (given 0); both blank is not stored
      if (qtyDiya == 0 && qtyMila == 0) {
        throw ApiException.badRequest(
            "Each line needs Given or Empty qty · " + product.getName());
      }
      if (qtyDiya > 0) {
        int reserved = reservedOnBill.getOrDefault(product.getId(), 0);
        int need = qtyDiya + reserved;
        if (openSession != null) {
          assertRollingVanHasStock(openSession, product, need);
        } else if (fromVan) {
          assertVanHasStock(openTrip, product, need);
        } else {
          assertFactoryHasStock(product, need);
        }
        reservedOnBill.put(product.getId(), reserved + qtyDiya);
      }
      VisitLine line = new VisitLine();
      line.setProductId(product.getId());
      line.setProductNameSnap(product.getName());
      line.setRateSnap(product.getDefaultRate());
      line.setQtyDiya(qtyDiya);
      line.setQtyMila(qtyMila);
      BigDecimal lineAmount = product.getDefaultRate().multiply(BigDecimal.valueOf(qtyDiya));
      line.setLineAmount(lineAmount);
      BigDecimal cogs = qtyDiya > 0 ? fifo.consume(product.getId(), qtyDiya) : BigDecimal.ZERO;
      line.setCogsSnap(cogs);
      total = total.add(lineAmount);
      visit.addLine(line);
      // Van sales already left factory at plant-out — don't deduct factory again.
      if (qtyDiya > 0 && !fromVan) {
        product.setStock(Math.max(0, product.getStock() - qtyDiya));
      }
    }

    BigDecimal paid = req.amountPaid() == null ? BigDecimal.ZERO : req.amountPaid();
    if (paid.compareTo(BigDecimal.ZERO) < 0) {
      throw ApiException.badRequest("Amount paid cannot be negative");
    }
    MoneyLimits.requireInRange(total, "Bill total");
    MoneyLimits.requireInRange(paid, "Amount collected");
    boolean paymentOnly = visit.getLines().isEmpty();
    if (paymentOnly && paid.compareTo(BigDecimal.ZERO) <= 0) {
      throw ApiException.badRequest("Add at least one product or a payment amount");
    }
    // Paid may exceed this bill + prior due → advance / customer credit (negative balance)
    BigDecimal balance = total.subtract(paid);
    MoneyLimits.requireInRange(balance, "Bill balance");

    visit.setAmountTotal(total);
    visit.setAmountPaid(paid);
    // Negative balance = advance credit on the customer's ledger
    visit.setBalance(balance);
    visit.setPaymentStatus(statusFor(total, paid));

    Visit saved = visits.save(visit);
    if (paid.compareTo(BigDecimal.ZERO) > 0) {
      Payment payment = new Payment();
      payment.setVisitId(saved.getId());
      payment.setAmount(paid);
      payment.setMode(req.paymentMode());
      payment.setPaidAt(saved.getVisitAt());
      payment.setRecordedBy(saved.getCreatedBy());
      payments.save(payment);
    }
    if (openSession != null) {
      applyRollingVanDelivery(openSession, saved.getLines(), 1);
      rollingSessions.save(openSession);
    } else if (openTrip != null) {
      applyVanDelivery(openTrip, saved.getLines(), 1);
      plantTrips.save(openTrip);
    }
    writeAudit(saved, "CREATE", null, snapshot(saved), "Created bill entry " + saved.getVisitNo());
    return toDto(saved);
  }

  @Transactional(readOnly = true)
  public VisitResponse get(Long id) {
    Visit visit = visits.findById(id).orElseThrow(() -> ApiException.notFound("Visit not found"));
    return toDto(visit);
  }

  @Transactional(readOnly = true)
  public List<VisitAuditResponse> audits(Long id) {
    if (!visits.existsById(id)) {
      throw ApiException.notFound("Visit not found");
    }
    return visitAudits.findByVisitIdOrderByCreatedAtDesc(id).stream()
        .map(a -> new VisitAuditResponse(
            a.getId(),
            a.getVisitId(),
            a.getAction(),
            a.getActorId(),
            a.getActorName(),
            a.getSummary(),
            a.getBeforeJson(),
            a.getAfterJson(),
            a.getCreatedAt()))
        .toList();
  }

  @Transactional
  public VisitResponse update(Long id, UpdateVisitRequest req) {
    Visit visit = visits.findById(id).orElseThrow(() -> ApiException.notFound("Visit not found"));
    if (visit.getStatus() != VisitStatus.ACTIVE) {
      throw ApiException.badRequest("Cannot edit a void visit");
    }
    if (visit.getBilledInvoiceId() != null) {
      throw ApiException.badRequest("This P&S entry is already billed and cannot be edited");
    }

    Map<String, Object> before = snapshot(visit);
    Map<Long, Integer> oldDiyaByProduct = diyaByProduct(visit.getLines());
    Map<Long, BigDecimal> oldCogsByProduct = cogsByProduct(visit.getLines());

    var me = SecurityUtils.requireUser();
    Long helperId = req.helperId() != null ? req.helperId() : visit.getHelperId();
    if (me.getRole() == UserRole.HELPER) {
      helperId = me.getId();
    }

    Instant visitAt = req.visitAt() != null ? req.visitAt() : visit.getVisitAt();
    visit.setHelperId(helperId);
    visit.setVisitAt(visitAt);
    visit.setPaymentMode(req.paymentMode());
    visit.setRemarks(req.remarks());
    visit.setUpdatedBy(me.getId());

    // Clear lines then rebuild (orphanRemoval)
    visit.getLines().clear();
    em.flush();

    BigDecimal total = BigDecimal.ZERO;
    List<LineRequest> lineReqs = req.lines() == null ? List.of() : req.lines();
    Map<Long, Integer> newDiyaAccum = new HashMap<>();
    for (LineRequest lineReq : lineReqs) {
      int qtyDiya = lineReq.qtyDiya() == null ? 0 : lineReq.qtyDiya();
      int qtyMila = lineReq.qtyMila() == null ? 0 : lineReq.qtyMila();
      if (qtyDiya < 0 || qtyMila < 0) {
        throw ApiException.badRequest("Quantities cannot be negative");
      }
      Product product = products.findById(lineReq.productId())
          .orElseThrow(() -> ApiException.notFound("Product not found: " + lineReq.productId()));
      if (qtyMila > 0 && !ProductRules.allowsEmptyReturn(product)) {
        throw ApiException.badRequest(
            "Empty return is only for jars · not allowed for " + product.getName());
      }
      if (!ProductRules.allowsEmptyReturn(product)) {
        qtyMila = 0;
      }
      if (qtyDiya == 0 && qtyMila == 0) {
        throw ApiException.badRequest(
            "Each line needs Given or Empty qty · " + product.getName());
      }
      VisitLine line = new VisitLine();
      line.setProductId(product.getId());
      line.setProductNameSnap(product.getName());
      line.setRateSnap(product.getDefaultRate());
      line.setQtyDiya(qtyDiya);
      line.setQtyMila(qtyMila);
      BigDecimal lineAmount = product.getDefaultRate().multiply(BigDecimal.valueOf(qtyDiya));
      line.setLineAmount(lineAmount);
      total = total.add(lineAmount);
      visit.addLine(line);
      if (qtyDiya > 0) {
        newDiyaAccum.merge(product.getId(), qtyDiya, Integer::sum);
      }
    }

    // Factory stock + FIFO COGS vs previous Given qty
    Set<Long> productIds = new HashSet<>();
    productIds.addAll(oldDiyaByProduct.keySet());
    productIds.addAll(newDiyaAccum.keySet());
    Map<Long, BigDecimal> newCogsByProduct = new HashMap<>();
    for (Long productId : productIds) {
      int oldQty = oldDiyaByProduct.getOrDefault(productId, 0);
      int newQty = newDiyaAccum.getOrDefault(productId, 0);
      BigDecimal oldCogs = oldCogsByProduct.getOrDefault(productId, BigDecimal.ZERO);
      int delta = newQty - oldQty;
      BigDecimal newCogs = oldCogs;
      boolean fromVan = visit.getPlantTripId() != null || visit.getRollingSessionId() != null;
      if (delta > 0) {
        Product product =
            products.findById(productId)
                .orElseThrow(() -> ApiException.notFound("Product not found: " + productId));
        RollingSession openSession =
            helperId == null ? null : rollingService.findOpenSessionForUser(helperId).orElse(null);
        if (openSession == null && visit.getRollingSessionId() != null) {
          openSession = rollingSessions.findById(visit.getRollingSessionId()).orElse(null);
        }
        if (openSession != null) {
          if (openSession.getStatus() != RollingSessionStatus.LOADED) {
            throw ApiException.badRequest(
                "Cannot increase Given after the van trip is closed");
          }
          openSession = rebuildRollingVanFromVisits(openSession);
          assertRollingVanHasStock(openSession, product, delta);
          fromVan = true;
        } else {
          PlantTrip openTrip =
              helperId == null
                  ? null
                  : plantTrips
                      .findFirstByHelperIdAndStatusOrderByStartedAtDesc(
                          helperId, PlantTripStatus.LOADED)
                      .orElse(null);
          if (fromVan || openTrip != null) {
            PlantTrip trip = openTrip;
            if (trip == null && visit.getPlantTripId() != null) {
              trip = plantTrips.findById(visit.getPlantTripId()).orElse(null);
            }
            if (trip == null || trip.getStatus() != PlantTripStatus.LOADED) {
              throw ApiException.badRequest(
                  "Cannot increase Given after the van trip is closed");
            }
            trip = rebuildVanFromVisits(trip);
            assertVanHasStock(trip, product, delta);
            fromVan = true;
          } else if (me.getRole() == UserRole.HELPER) {
            throw ApiException.badRequest("Load stock from plant before selling");
          } else {
            assertFactoryHasStock(product, delta);
          }
        }
        newCogs = oldCogs.add(fifo.consume(productId, delta));
      } else if (delta < 0 && oldQty > 0) {
        int returned = -delta;
        BigDecimal unit =
            oldCogs.divide(BigDecimal.valueOf(oldQty), 4, RoundingMode.HALF_UP);
        fifo.recordRestock(productId, returned, unit, "Visit edit restock");
        newCogs =
            oldCogs
                .multiply(BigDecimal.valueOf(newQty))
                .divide(BigDecimal.valueOf(oldQty), 2, RoundingMode.HALF_UP);
      }
      newCogsByProduct.put(productId, newCogs.setScale(2, RoundingMode.HALF_UP));
      // Only admin/factory bills adjust factory stock; van bills already moved stock at plant-out.
      if (delta != 0 && !fromVan) {
        products.findById(productId).ifPresent(product ->
            product.setStock(Math.max(0, product.getStock() - delta)));
      }
    }
    for (VisitLine line : visit.getLines()) {
      int q = line.getQtyDiya() == null ? 0 : line.getQtyDiya();
      if (q <= 0) {
        line.setCogsSnap(BigDecimal.ZERO);
        continue;
      }
      int productTotal = newDiyaAccum.getOrDefault(line.getProductId(), q);
      BigDecimal productCogs =
          newCogsByProduct.getOrDefault(line.getProductId(), BigDecimal.ZERO);
      if (productTotal <= 0) {
        line.setCogsSnap(BigDecimal.ZERO);
      } else {
        line.setCogsSnap(
            productCogs
                .multiply(BigDecimal.valueOf(q))
                .divide(BigDecimal.valueOf(productTotal), 2, RoundingMode.HALF_UP));
      }
    }

    BigDecimal paid = req.amountPaid() == null ? BigDecimal.ZERO : req.amountPaid();
    if (paid.compareTo(BigDecimal.ZERO) < 0) {
      throw ApiException.badRequest("Amount paid cannot be negative");
    }
    MoneyLimits.requireInRange(total, "Bill total");
    MoneyLimits.requireInRange(paid, "Amount collected");
    boolean paymentOnly = visit.getLines().isEmpty();
    if (paymentOnly && paid.compareTo(BigDecimal.ZERO) <= 0) {
      throw ApiException.badRequest("Add at least one product or a payment amount");
    }
    BigDecimal balance = total.subtract(paid);
    MoneyLimits.requireInRange(balance, "Bill balance");

    visit.setAmountTotal(total);
    visit.setAmountPaid(paid);
    visit.setBalance(balance);
    visit.setPaymentStatus(statusFor(total, paid));

    syncVisitPayments(visit, paid, req.paymentMode(), me.getId());

    Visit saved = visits.save(visit);

    // Rebuild open van stock from active visits when linked
    if (saved.getRollingSessionId() != null) {
      rollingSessions
          .findById(saved.getRollingSessionId())
          .filter(s -> s.getStatus() == RollingSessionStatus.LOADED)
          .ifPresent(this::rebuildRollingVanFromVisits);
    } else if (saved.getHelperId() != null) {
      plantTrips
          .findFirstByHelperIdAndStatusOrderByStartedAtDesc(saved.getHelperId(), PlantTripStatus.LOADED)
          .ifPresent(this::rebuildVanFromVisits);
    }

    Map<String, Object> after = snapshot(saved);
    writeAudit(saved, "UPDATE", before, after, summarizeUpdate(before, after));
    return toDto(saved);
  }

  @Transactional
  public VisitResponse addPayment(Long id, PaymentRequest req) {
    Visit visit = visits.findById(id).orElseThrow(() -> ApiException.notFound("Visit not found"));
    if (visit.getStatus() != VisitStatus.ACTIVE) throw ApiException.badRequest("Visit is void");
    if (req.amount().compareTo(BigDecimal.ZERO) <= 0) throw ApiException.badRequest("Amount must be > 0");
    MoneyLimits.requireInRange(req.amount(), "Payment amount");
    Map<String, Object> before = snapshot(visit);
    BigDecimal newPaid = visit.getAmountPaid().add(req.amount());
    MoneyLimits.requireInRange(newPaid, "Amount paid");
    if (newPaid.compareTo(visit.getAmountTotal()) > 0) {
      throw ApiException.badRequest("Payment exceeds balance");
    }
    visit.setAmountPaid(newPaid);
    visit.setBalance(visit.getAmountTotal().subtract(newPaid));
    visit.setPaymentStatus(statusFor(visit.getAmountTotal(), newPaid));
    visit.setPaymentMode(req.mode());
    visit.setUpdatedBy(SecurityUtils.requireUser().getId());

    Payment payment = new Payment();
    payment.setVisitId(visit.getId());
    payment.setAmount(req.amount());
    payment.setMode(req.mode());
    payment.setPaidAt(Instant.now());
    payment.setRecordedBy(visit.getUpdatedBy());
    payments.save(payment);
    Visit saved = visits.save(visit);
    writeAudit(
        saved,
        "UPDATE",
        before,
        snapshot(saved),
        "Added payment " + req.amount());
    return toDto(saved);
  }

  @Transactional
  public VisitResponse voidVisit(Long id, VoidRequest req) {
    Visit visit = visits.findById(id).orElseThrow(() -> ApiException.notFound("Visit not found"));
    if (visit.getStatus() == VisitStatus.VOID) {
      return toDto(visit);
    }
    if (visit.getBilledInvoiceId() != null) {
      throw ApiException.badRequest(
          "This P&S entry is already billed and cannot be removed from the ledger");
    }
    Map<String, Object> before = snapshot(visit);
    visit.setStatus(VisitStatus.VOID);
    visit.setVoidReason(req.reason());
    visit.setUpdatedBy(SecurityUtils.requireUser().getId());

    // Open trip/session: delivery didn't happen — always unwind van delivered/empties
    if (visit.getRollingSessionId() != null) {
      rollingSessions
          .findById(visit.getRollingSessionId())
          .filter(s -> s.getStatus() == RollingSessionStatus.LOADED)
          .ifPresent(
              session -> {
                applyRollingVanDelivery(session, visit.getLines(), -1);
                rollingSessions.save(session);
              });
    } else if (visit.getHelperId() != null) {
      plantTrips
          .findFirstByHelperIdAndStatusOrderByStartedAtDesc(visit.getHelperId(), PlantTripStatus.LOADED)
          .ifPresent(trip -> {
            applyVanDelivery(trip, visit.getLines(), -1);
            plantTrips.save(trip);
          });
    }

    // Factory stock restore only for admin bills that deducted factory (no van trip).
    // Van visits already unwind van qty above; plant return puts unsold back to factory.
    if (Boolean.TRUE.equals(req.restoreStock())
        && visit.getPlantTripId() == null
        && visit.getRollingSessionId() == null) {
      restoreFactoryStock(visit.getLines());
    }

    Visit saved = visits.save(visit);
    String summary = "Removed bill entry"
        + (Boolean.TRUE.equals(req.restoreStock()) ? " · stock restored" : "")
        + (req.reason() != null && !req.reason().isBlank() ? " · " + req.reason().trim() : "");
    writeAudit(saved, "VOID", before, snapshot(saved), summary);
    return toDto(saved);
  }

  private void restoreFactoryStock(List<VisitLine> visitLines) {
    if (visitLines == null || visitLines.isEmpty()) return;
    for (VisitLine vl : visitLines) {
      int diya = vl.getQtyDiya() == null ? 0 : vl.getQtyDiya();
      if (diya <= 0 || vl.getProductId() == null) continue;
      BigDecimal cogs = vl.getCogsSnap() == null ? BigDecimal.ZERO : vl.getCogsSnap();
      BigDecimal unit =
          cogs.divide(BigDecimal.valueOf(diya), 4, RoundingMode.HALF_UP);
      fifo.recordRestock(vl.getProductId(), diya, unit, "Void restore");
      products.findById(vl.getProductId()).ifPresent(product ->
          product.setStock(product.getStock() + diya));
    }
  }

  private static Map<Long, BigDecimal> cogsByProduct(List<VisitLine> lines) {
    Map<Long, BigDecimal> map = new HashMap<>();
    if (lines == null) return map;
    for (VisitLine line : lines) {
      if (line.getProductId() == null) continue;
      BigDecimal cogs = line.getCogsSnap() == null ? BigDecimal.ZERO : line.getCogsSnap();
      map.merge(line.getProductId(), cogs, BigDecimal::add);
    }
    return map;
  }

  private RollingSession rebuildRollingVanFromVisits(RollingSession session) {
    Map<Long, long[]> byProduct = new HashMap<>();
    for (Object[] row : visits.sumGivenEmptyByProductForRollingSession(session.getId())) {
      Long productId = (Long) row[0];
      long diya = ((Number) row[1]).longValue();
      long mila = ((Number) row[2]).longValue();
      byProduct.put(productId, new long[] {diya, mila});
    }
    boolean changed = false;
    for (RollingSessionLine line : session.getLines()) {
      long[] sums = byProduct.getOrDefault(line.getProductId(), new long[] {0, 0});
      int delivered = (int) Math.min(line.getQtyLifted(), Math.max(0, sums[0]));
      int empties = (int) Math.max(0, sums[1]);
      if (line.getQtyDelivered() != delivered || line.getQtyEmpties() != empties) {
        line.setQtyDelivered(delivered);
        line.setQtyEmpties(empties);
        changed = true;
      }
    }
    return changed ? rollingSessions.save(session) : session;
  }

  private void assertRollingVanHasStock(RollingSession session, Product product, int qtyNeeded) {
    RollingSessionLine tripLine =
        session.getLines().stream()
            .filter(l -> product.getId().equals(l.getProductId()))
            .findFirst()
            .orElse(null);
    if (tripLine == null) {
      throw ApiException.badRequest(product.getName() + " was not loaded on this trip");
    }
    int left = Math.max(0, tripLine.getQtyLifted() - tripLine.getQtyDelivered());
    if (qtyNeeded > left) {
      throw ApiException.badRequest(
          left <= 0
              ? product.getName() + " is not available in the van"
              : "Only " + left + " " + product.getName() + " left in van");
    }
  }

  private void applyRollingVanDelivery(RollingSession session, List<VisitLine> visitLines, int sign) {
    if (session == null || visitLines == null || visitLines.isEmpty()) return;
    for (VisitLine vl : visitLines) {
      int diya = vl.getQtyDiya() == null ? 0 : vl.getQtyDiya();
      int mila = vl.getQtyMila() == null ? 0 : vl.getQtyMila();
      if (diya == 0 && mila == 0) continue;
      RollingSessionLine tripLine =
          session.getLines().stream()
              .filter(l -> vl.getProductId().equals(l.getProductId()))
              .findFirst()
              .orElse(null);
      if (tripLine == null) continue;
      int nextDelivered = Math.max(0, tripLine.getQtyDelivered() + (sign * diya));
      tripLine.setQtyDelivered(Math.min(tripLine.getQtyLifted(), nextDelivered));
      tripLine.setQtyEmpties(Math.max(0, tripLine.getQtyEmpties() + (sign * mila)));
    }
  }

  /**
   * Recompute qtyDelivered / qtyEmpties from active visits since trip start.
   * Fixes open trips where earlier visits never reduced van stock.
   */
  private PlantTrip rebuildVanFromVisits(PlantTrip trip) {
    Map<Long, long[]> byProduct = new HashMap<>();
    for (Object[] row : visits.sumGivenEmptyByProductSince(trip.getHelperId(), trip.getStartedAt())) {
      Long productId = (Long) row[0];
      long diya = ((Number) row[1]).longValue();
      long mila = ((Number) row[2]).longValue();
      byProduct.put(productId, new long[] {diya, mila});
    }
    boolean changed = false;
    for (PlantTripLine line : trip.getLines()) {
      long[] sums = byProduct.getOrDefault(line.getProductId(), new long[] {0, 0});
      int delivered = (int) Math.min(line.getQtyLifted(), Math.max(0, sums[0]));
      int empties = (int) Math.max(0, sums[1]);
      if (line.getQtyDelivered() != delivered || line.getQtyEmpties() != empties) {
        line.setQtyDelivered(delivered);
        line.setQtyEmpties(empties);
        changed = true;
      }
    }
    return changed ? plantTrips.save(trip) : trip;
  }

  private void assertVanHasStock(PlantTrip trip, Product product, int qtyNeeded) {
    PlantTripLine tripLine = trip.getLines().stream()
        .filter(l -> product.getId().equals(l.getProductId()))
        .findFirst()
        .orElse(null);
    if (tripLine == null) {
      throw ApiException.badRequest(product.getName() + " was not loaded on this trip");
    }
    int left = Math.max(0, tripLine.getQtyLifted() - tripLine.getQtyDelivered());
    if (qtyNeeded > left) {
      throw ApiException.badRequest(
          left <= 0
              ? product.getName() + " is not available in the van"
              : "Only " + left + " " + product.getName() + " left in van");
    }
  }

  private void assertFactoryHasStock(Product product, int qtyNeeded) {
    int left = product.getStock() == null ? 0 : Math.max(0, product.getStock());
    if (qtyNeeded > left) {
      throw ApiException.badRequest(
          left <= 0
              ? product.getName() + " is out of stock"
              : "Only " + left + " " + product.getName() + " in stock");
    }
  }

  /** sign +1 on deliver, -1 on void — updates open trip van stock. */
  private void applyVanDelivery(PlantTrip trip, List<VisitLine> visitLines, int sign) {
    if (trip == null || visitLines == null || visitLines.isEmpty()) return;
    for (VisitLine vl : visitLines) {
      int diya = vl.getQtyDiya() == null ? 0 : vl.getQtyDiya();
      int mila = vl.getQtyMila() == null ? 0 : vl.getQtyMila();
      if (diya == 0 && mila == 0) continue;
      PlantTripLine tripLine = trip.getLines().stream()
          .filter(l -> vl.getProductId().equals(l.getProductId()))
          .findFirst()
          .orElse(null);
      if (tripLine == null) continue;
      int nextDelivered = Math.max(0, tripLine.getQtyDelivered() + (sign * diya));
      tripLine.setQtyDelivered(Math.min(tripLine.getQtyLifted(), nextDelivered));
      int nextEmpties = Math.max(0, tripLine.getQtyEmpties() + (sign * mila));
      tripLine.setQtyEmpties(nextEmpties);
    }
  }

  private String nextVisitNo() {
    em.createNativeQuery("UPDATE visit_sequences SET last_seq = last_seq + 1 WHERE id = 1").executeUpdate();
    Number seq = (Number) em.createNativeQuery("SELECT last_seq FROM visit_sequences WHERE id = 1").getSingleResult();
    return String.format("PA-%06d", seq.longValue());
  }

  private PaymentStatus statusFor(BigDecimal total, BigDecimal paid) {
    if (paid.compareTo(BigDecimal.ZERO) <= 0) return PaymentStatus.PENDING;
    if (paid.compareTo(total) >= 0) return PaymentStatus.PAID;
    return PaymentStatus.PARTIAL;
  }

  private List<VisitResponse> toDtoList(List<Visit> list) {
    if (list == null || list.isEmpty()) {
      return List.of();
    }

    Set<Long> customerIds = new HashSet<>();
    Set<Long> helperIds = new HashSet<>();
    for (Visit v : list) {
      if (v.getCustomerId() != null) customerIds.add(v.getCustomerId());
      if (v.getHelperId() != null) helperIds.add(v.getHelperId());
    }

    Map<Long, Customer> customerById = indexById(customers.findAllById(customerIds), Customer::getId);
    Map<Long, User> helperById = indexById(users.findAllById(helperIds), User::getId);

    return list.stream()
        .map(v -> toDto(v, customerById, helperById))
        .toList();
  }

  private VisitResponse toDto(Visit v) {
    return toDtoList(List.of(v)).get(0);
  }

  private VisitResponse toDto(
      Visit v,
      Map<Long, Customer> customerById,
      Map<Long, User> helperById) {
    Customer customer = customerById.get(v.getCustomerId());
    User helper = v.getHelperId() == null ? null : helperById.get(v.getHelperId());
    List<LineResponse> lines = v.getLines().stream()
        .map(l -> new LineResponse(
            l.getProductId(), l.getProductNameSnap(), l.getRateSnap(),
            l.getQtyDiya(), l.getQtyMila(), l.getLineAmount()))
        .toList();
    return new VisitResponse(
        v.getId(),
        v.getVisitNo(),
        v.getCustomerId(),
        customer != null ? customer.getName() : "",
        customer != null ? customer.getPhone() : null,
        customer != null ? customer.getCityArea() : null,
        customer != null ? customer.getCardNo() : null,
        customer != null ? customer.getAvatarPath() : null,
        v.getHelperId(),
        helper != null ? helper.getName() : null,
        helper != null ? helper.getAvatarPath() : null,
        v.getPlantTripId(),
        v.getVisitAt(),
        v.getPaymentMode(),
        v.getPaymentStatus(),
        v.getAmountTotal(),
        v.getAmountPaid(),
        v.getBalance(),
        v.getRemarks(),
        v.getStatus(),
        lines);
  }

  private static <T> Map<Long, T> indexById(Iterable<T> items, Function<T, Long> idFn) {
    Map<Long, T> map = new HashMap<>();
    for (T item : items) {
      map.put(idFn.apply(item), item);
    }
    return map;
  }

  private void syncVisitPayments(Visit visit, BigDecimal paid, PaymentMode mode, Long actorId) {
    payments.deleteByVisitId(visit.getId());
    if (paid.compareTo(BigDecimal.ZERO) > 0) {
      Payment payment = new Payment();
      payment.setVisitId(visit.getId());
      payment.setAmount(paid);
      payment.setMode(mode);
      payment.setPaidAt(visit.getVisitAt());
      payment.setRecordedBy(actorId);
      payments.save(payment);
    }
  }

  private static Map<Long, Integer> diyaByProduct(List<VisitLine> lines) {
    Map<Long, Integer> map = new HashMap<>();
    if (lines == null) return map;
    for (VisitLine line : lines) {
      if (line.getProductId() == null) continue;
      int diya = line.getQtyDiya() == null ? 0 : line.getQtyDiya();
      map.merge(line.getProductId(), diya, Integer::sum);
    }
    return map;
  }

  private Map<String, Object> snapshot(Visit visit) {
    Map<String, Object> snap = new LinkedHashMap<>();
    snap.put("visitNo", visit.getVisitNo());
    snap.put("visitAt", visit.getVisitAt() == null ? null : visit.getVisitAt().toString());
    snap.put("helperId", visit.getHelperId());
    snap.put("paymentMode", visit.getPaymentMode() == null ? null : visit.getPaymentMode().name());
    snap.put("paymentStatus", visit.getPaymentStatus() == null ? null : visit.getPaymentStatus().name());
    snap.put("amountTotal", visit.getAmountTotal());
    snap.put("amountPaid", visit.getAmountPaid());
    snap.put("balance", visit.getBalance());
    snap.put("remarks", visit.getRemarks());
    snap.put("status", visit.getStatus() == null ? null : visit.getStatus().name());
    List<Map<String, Object>> lines = new ArrayList<>();
    if (visit.getLines() != null) {
      for (VisitLine line : visit.getLines()) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("productId", line.getProductId());
        row.put("productName", line.getProductNameSnap());
        row.put("rate", line.getRateSnap());
        row.put("qtyDiya", line.getQtyDiya());
        row.put("qtyMila", line.getQtyMila());
        row.put("lineAmount", line.getLineAmount());
        lines.add(row);
      }
    }
    snap.put("lines", lines);
    return snap;
  }

  private void writeAudit(
      Visit visit,
      String action,
      Map<String, Object> before,
      Map<String, Object> after,
      String summary) {
    var me = SecurityUtils.requireUser();
    VisitAudit audit = new VisitAudit();
    audit.setVisitId(visit.getId());
    audit.setAction(action);
    audit.setActorId(me.getId());
    audit.setActorName(me.getName());
    audit.setSummary(blank(summary));
    audit.setBeforeJson(toJson(before));
    audit.setAfterJson(toJson(after));
    visitAudits.save(audit);
  }

  private String toJson(Map<String, Object> value) {
    return jsonValue(value);
  }

  private String jsonValue(Object value) {
    if (value == null) return null;
    try {
      return objectMapper.writeValueAsString(value);
    } catch (JsonProcessingException e) {
      return null;
    }
  }

  private String summarizeUpdate(Map<String, Object> before, Map<String, Object> after) {
    List<String> parts = new ArrayList<>();
    if (before == null || after == null) return "Updated bill entry";
    if (!eq(before.get("visitAt"), after.get("visitAt"))) parts.add("date");
    if (!eq(before.get("amountPaid"), after.get("amountPaid"))) parts.add("amount paid");
    if (!eq(before.get("amountTotal"), after.get("amountTotal"))) parts.add("bill total");
    if (!eq(before.get("paymentMode"), after.get("paymentMode"))) parts.add("payment mode");
    if (!eq(before.get("remarks"), after.get("remarks"))) parts.add("remarks");
    if (!eq(before.get("helperId"), after.get("helperId"))) parts.add("helper");
    if (!eq(jsonValue(lineFingerprint(before)), jsonValue(lineFingerprint(after)))) {
      parts.add("products");
    }
    if (parts.isEmpty()) return "Updated bill entry";
    return "Updated " + String.join(", ", parts);
  }

  private static List<Map<String, Object>> lineFingerprint(Map<String, Object> snap) {
    Object raw = snap.get("lines");
    if (!(raw instanceof List<?> list)) return List.of();
    List<Map<String, Object>> out = new ArrayList<>();
    for (Object item : list) {
      if (!(item instanceof Map<?, ?> m)) continue;
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("productId", m.get("productId"));
      row.put("qtyDiya", m.get("qtyDiya"));
      row.put("qtyMila", m.get("qtyMila"));
      Object rate = m.get("rate");
      row.put("rate", rate instanceof BigDecimal bd ? bd.stripTrailingZeros().toPlainString() : rate);
      out.add(row);
    }
    return out;
  }

  private static boolean eq(Object a, Object b) {
    if (a == null && b == null) return true;
    if (a == null || b == null) return false;
    if (a instanceof BigDecimal ba && b instanceof BigDecimal bb) {
      return ba.compareTo(bb) == 0;
    }
    return a.equals(b);
  }

  private static String blank(String s) {
    return s == null || s.isBlank() ? null : s.trim();
  }
}
