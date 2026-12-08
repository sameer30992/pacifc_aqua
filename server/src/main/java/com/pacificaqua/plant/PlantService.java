package com.pacificaqua.plant;

import com.pacificaqua.auth.SecurityUtils;
import com.pacificaqua.auth.UserPrincipal;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.PlantTrip;
import com.pacificaqua.domain.PlantTripLine;
import com.pacificaqua.domain.Product;
import com.pacificaqua.domain.enums.PlantTripStatus;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.plant.PlantDtos.*;
import com.pacificaqua.repo.PlantTripRepository;
import com.pacificaqua.repo.ProductRepository;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.repo.VisitRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlantService {
  private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

  private final PlantTripRepository trips;
  private final ProductRepository products;
  private final UserRepository users;
  private final VisitRepository visits;

  public PlantService(
      PlantTripRepository trips,
      ProductRepository products,
      UserRepository users,
      VisitRepository visits) {
    this.trips = trips;
    this.products = products;
    this.users = users;
    this.visits = visits;
  }

  @Transactional(readOnly = true)
  public List<TripResponse> list(LocalDate from, LocalDate to) {
    LocalDate end = to;
    LocalDate start = from;
    if (start == null && end == null) {
      // Default: last 14 days — avoids unbounded plant history on every open.
      end = LocalDate.now(ZONE);
      start = end.minusDays(13);
    } else if (start == null) {
      start = end.minusDays(13);
    } else if (end == null) {
      end = start.plusDays(13);
    }
    Instant fromTs = start.atStartOfDay(ZONE).toInstant();
    Instant toTs = end.plusDays(1).atStartOfDay(ZONE).toInstant();
    return toDtoList(trips.search(fromTs, toTs));
  }

  @Transactional(readOnly = true)
  public PlantSummary summary() {
    int jarInPlant = products.findAll().stream()
        .filter(p -> "jar".equalsIgnoreCase(p.getCode()) || p.getName().toLowerCase().contains("20 l"))
        .mapToInt(Product::getStock)
        .sum();
    LocalDate today = LocalDate.now(ZONE);
    Instant from = today.atStartOfDay(ZONE).toInstant();
    Instant to = today.plusDays(1).atStartOfDay(ZONE).toInstant();
    int lifted = 0;
    int delivered = 0;
    int empties = 0;
    for (PlantTrip trip : trips.search(from, to)) {
      for (PlantTripLine line : trip.getLines()) {
        lifted += line.getQtyLifted();
        delivered += line.getQtyDelivered();
        empties += line.getQtyEmpties();
      }
    }
    return new PlantSummary(jarInPlant, lifted, delivered, empties);
  }

  @Transactional
  public TripResponse openMine() {
    UserPrincipal me = SecurityUtils.requireUser();
    return trips
        .findFirstByHelperIdAndStatusOrderByStartedAtDesc(me.getId(), PlantTripStatus.LOADED)
        .map(trip -> toDto(syncVanFromVisits(trip)))
        .orElse(null);
  }

  /** Rebuild delivered/empties on open trip from active visits since trip start. */
  private PlantTrip syncVanFromVisits(PlantTrip trip) {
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
    return changed ? trips.save(trip) : trip;
  }

  @Transactional
  public TripResponse create(CreateTripRequest req) {
    UserPrincipal me = SecurityUtils.requireUser();
    long helperId = req.helperId();
    if (me.getRole() == UserRole.HELPER && !me.getId().equals(helperId)) {
      throw ApiException.forbidden("Cannot load trip for another user");
    }
    users.findById(helperId).orElseThrow(() -> ApiException.notFound("User not found"));
    trips
        .findFirstByHelperIdAndStatusOrderByStartedAtDesc(helperId, PlantTripStatus.LOADED)
        .ifPresent(
            open -> {
              throw ApiException.conflict("Open trip already exists — return to plant first");
            });
    PlantTrip trip = new PlantTrip();
    trip.setHelperId(helperId);
    trip.setStartedAt(req.startedAt() != null ? req.startedAt() : Instant.now());
    trip.setStatus(PlantTripStatus.LOADED);
    trip.setNotes(req.notes());
    if (req.lines() == null || req.lines().isEmpty()) {
      throw ApiException.badRequest("Add at least one product to load");
    }
    // Sum lifts per product so duplicate lines can't bypass stock.
    java.util.Map<Long, Integer> liftByProduct = new java.util.HashMap<>();
    for (TripLineRequest lineReq : req.lines()) {
      int qty = lineReq.qtyLifted() == null ? 0 : lineReq.qtyLifted();
      if (qty < 0) throw ApiException.badRequest("Load qty cannot be negative");
      if (qty == 0) continue;
      liftByProduct.merge(lineReq.productId(), qty, Integer::sum);
    }
    if (liftByProduct.isEmpty()) {
      throw ApiException.badRequest("Add at least one product qty");
    }
    for (var entry : liftByProduct.entrySet()) {
      Product product =
          products
              .findById(entry.getKey())
              .orElseThrow(() -> ApiException.notFound("Product not found"));
      int need = entry.getValue();
      int left = product.getStock() == null ? 0 : Math.max(0, product.getStock());
      if (need > left) {
        throw ApiException.badRequest(
            left <= 0
                ? product.getName() + " is out of stock at plant"
                : "Only " + left + " " + product.getName() + " in plant stock");
      }
    }
    for (TripLineRequest lineReq : req.lines()) {
      int qty = lineReq.qtyLifted() == null ? 0 : lineReq.qtyLifted();
      if (qty <= 0) continue;
      Product product = products.findById(lineReq.productId())
          .orElseThrow(() -> ApiException.notFound("Product not found"));
      PlantTripLine line = new PlantTripLine();
      line.setProductId(product.getId());
      line.setQtyLifted(qty);
      line.setQtyDelivered(lineReq.qtyDelivered() == null ? 0 : lineReq.qtyDelivered());
      line.setQtyReturnedFull(lineReq.qtyReturnedFull() == null ? 0 : lineReq.qtyReturnedFull());
      line.setQtyEmpties(lineReq.qtyEmpties() == null ? 0 : lineReq.qtyEmpties());
      line.setVarianceNote(lineReq.varianceNote());
      trip.addLine(line);
      product.setStock(Math.max(0, product.getStock() - qty));
    }
    return toDto(trips.save(trip));
  }

  @Transactional
  public TripResponse close(Long id, CloseTripRequest req) {
    UserPrincipal me = SecurityUtils.requireUser();
    PlantTrip trip = trips.findById(id).orElseThrow(() -> ApiException.notFound("Trip not found"));
    if (trip.getStatus() != PlantTripStatus.LOADED) {
      throw ApiException.badRequest("Trip is already closed");
    }
    if (me.getRole() == UserRole.HELPER && !me.getId().equals(trip.getHelperId())) {
      throw ApiException.forbidden("Cannot close another user's trip");
    }
    Map<Long, PlantTripLine> byProduct = new HashMap<>();
    for (PlantTripLine line : trip.getLines()) {
      byProduct.put(line.getProductId(), line);
    }
    for (TripLineRequest lineReq : req.lines()) {
      PlantTripLine line = byProduct.get(lineReq.productId());
      if (line == null) {
        Product product = products.findById(lineReq.productId())
            .orElseThrow(() -> ApiException.notFound("Product not found"));
        line = new PlantTripLine();
        line.setProductId(product.getId());
        line.setQtyLifted(0);
        trip.addLine(line);
      }
      int returned = lineReq.qtyReturnedFull() == null ? 0 : lineReq.qtyReturnedFull();
      int empties = lineReq.qtyEmpties() == null ? 0 : lineReq.qtyEmpties();
      line.setQtyDelivered(lineReq.qtyDelivered() == null ? line.getQtyDelivered() : lineReq.qtyDelivered());
      line.setQtyReturnedFull(returned);
      line.setQtyEmpties(empties);
      line.setVarianceNote(lineReq.varianceNote());
      products.findById(line.getProductId()).ifPresent(product ->
          product.setStock(product.getStock() + returned));
    }
    trip.setStatus(PlantTripStatus.CLOSED);
    trip.setClosedAt(Instant.now());
    if (req.notes() != null && !req.notes().isBlank()) {
      trip.setNotes(req.notes());
    }
    return toDto(trips.save(trip));
  }

  private List<TripResponse> toDtoList(List<PlantTrip> list) {
    if (list == null || list.isEmpty()) return List.of();
    Set<Long> helperIds = new HashSet<>();
    Set<Long> productIds = new HashSet<>();
    for (PlantTrip t : list) {
      if (t.getHelperId() != null) helperIds.add(t.getHelperId());
      for (PlantTripLine l : t.getLines()) {
        if (l.getProductId() != null) productIds.add(l.getProductId());
      }
    }
    Map<Long, com.pacificaqua.domain.User> helperById = new HashMap<>();
    for (var u : users.findAllById(helperIds)) helperById.put(u.getId(), u);
    Map<Long, Product> productById = new HashMap<>();
    for (Product p : products.findAllById(productIds)) productById.put(p.getId(), p);
    return list.stream().map(t -> toDto(t, helperById, productById)).toList();
  }

  private TripResponse toDto(PlantTrip t) {
    return toDtoList(List.of(t)).get(0);
  }

  private TripResponse toDto(
      PlantTrip t,
      Map<Long, com.pacificaqua.domain.User> helperById,
      Map<Long, Product> productById) {
    var helper = helperById.get(t.getHelperId());
    String helperName = helper != null ? helper.getName() : "";
    String helperAvatar = helper != null ? helper.getAvatarPath() : null;
    List<TripLineResponse> lines = t.getLines().stream().map(l -> {
      Product p = productById.get(l.getProductId());
      String name = p != null ? p.getName() : "?";
      return new TripLineResponse(
          l.getProductId(), name, l.getQtyLifted(), l.getQtyDelivered(),
          l.getQtyReturnedFull(), l.getQtyEmpties(), l.getVarianceNote());
    }).toList();
    return new TripResponse(
        t.getId(), t.getHelperId(), helperName, helperAvatar, t.getStartedAt(), t.getClosedAt(),
        t.getStatus(), t.getNotes(), lines);
  }
}
