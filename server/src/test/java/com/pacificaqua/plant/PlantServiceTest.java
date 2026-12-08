package com.pacificaqua.plant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.PlantTrip;
import com.pacificaqua.domain.PlantTripLine;
import com.pacificaqua.domain.Product;
import com.pacificaqua.domain.User;
import com.pacificaqua.domain.enums.PlantTripStatus;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.plant.PlantDtos.CloseTripRequest;
import com.pacificaqua.plant.PlantDtos.CreateTripRequest;
import com.pacificaqua.plant.PlantDtos.TripLineRequest;
import com.pacificaqua.repo.PlantTripRepository;
import com.pacificaqua.repo.ProductRepository;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.repo.VisitRepository;
import com.pacificaqua.test.SecurityTestSupport;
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

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlantServiceTest {

  @Mock PlantTripRepository trips;
  @Mock ProductRepository products;
  @Mock UserRepository users;
  @Mock VisitRepository visits;

  @InjectMocks PlantService service;

  @BeforeEach
  void auth() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(5L));
  }

  @AfterEach
  void clear() {
    SecurityTestSupport.clear();
  }

  @Test
  void listDefaultRange() {
    when(trips.search(any(), any())).thenReturn(List.of());
    assertEquals(0, service.list(null, null).size());
  }

  @Test
  void summaryAggregatesLines() {
    Product jar = product(1L, "jar", 50);
    when(products.findAll()).thenReturn(List.of(jar));
    PlantTrip trip = new PlantTrip();
    PlantTripLine line = new PlantTripLine();
    line.setProductId(1L);
    line.setQtyLifted(10);
    line.setQtyDelivered(6);
    line.setQtyEmpties(2);
    trip.addLine(line);
    when(trips.search(any(), any())).thenReturn(List.of(trip));
    var s = service.summary();
    assertEquals(50, s.jarInPlant());
    assertEquals(10, s.liftedToday());
  }

  @Test
  void openMineEmpty() {
    when(trips.findFirstByHelperIdAndStatusOrderByStartedAtDesc(5L, PlantTripStatus.LOADED))
        .thenReturn(Optional.empty());
    assertNull(service.openMine());
  }

  @Test
  void createRejectsOtherHelper() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(5L));
    var req = new CreateTripRequest(9L, null, null, List.of(new TripLineRequest(1L, 1, null, null, null, null)));
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createRejectsOpenTrip() {
    when(users.findById(5L)).thenReturn(Optional.of(user(5L)));
    when(trips.findFirstByHelperIdAndStatusOrderByStartedAtDesc(5L, PlantTripStatus.LOADED))
        .thenReturn(Optional.of(new PlantTrip()));
    var req = new CreateTripRequest(5L, null, null, List.of(new TripLineRequest(1L, 1, null, null, null, null)));
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createSuccessDeductsStock() {
    when(users.findById(5L)).thenReturn(Optional.of(user(5L)));
    when(trips.findFirstByHelperIdAndStatusOrderByStartedAtDesc(5L, PlantTripStatus.LOADED))
        .thenReturn(Optional.empty());
    Product p = product(1L, "Jar", 10);
    when(products.findById(1L)).thenReturn(Optional.of(p));
    when(trips.save(any(PlantTrip.class))).thenAnswer(inv -> {
      PlantTrip t = inv.getArgument(0);
      org.springframework.test.util.ReflectionTestUtils.setField(t, "id", 100L);
      t.setHelperId(5L);
      t.setStartedAt(Instant.now());
      return t;
    });
    when(users.findAllById(any())).thenReturn(List.of(user(5L)));
    when(products.findAllById(any())).thenReturn(List.of(p));

    var req =
        new CreateTripRequest(
            5L, Instant.now(), "notes", List.of(new TripLineRequest(1L, 3, 0, 0, 0, null)));
    var resp = service.create(req);
    assertEquals(100L, resp.id());
    assertEquals(7, p.getStock());
  }

  @Test
  void listWithFromDateOnly() {
    LocalDate from = LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(3);
    when(trips.search(any(), any())).thenReturn(List.of());
    assertEquals(0, service.list(from, null).size());
  }

  @Test
  void listTripsPopulatesDto() {
    PlantTrip trip = new PlantTrip();
    org.springframework.test.util.ReflectionTestUtils.setField(trip, "id", 9L);
    trip.setHelperId(5L);
    trip.setStartedAt(Instant.now());
    trip.setStatus(PlantTripStatus.LOADED);
    PlantTripLine line = new PlantTripLine();
    line.setProductId(1L);
    line.setQtyLifted(2);
    trip.addLine(line);
    when(trips.search(any(), any())).thenReturn(List.of(trip));
    when(users.findAllById(any())).thenReturn(List.of(user(5L)));
    when(products.findAllById(any())).thenReturn(List.of(product(1L, "Jar", 5)));
    assertEquals("H", service.list(null, null).get(0).helperName());
  }

  @Test
  void openMineSyncsFromVisits() {
    PlantTrip trip = new PlantTrip();
    org.springframework.test.util.ReflectionTestUtils.setField(trip, "id", 2L);
    trip.setHelperId(5L);
    trip.setStartedAt(Instant.now());
    trip.setStatus(PlantTripStatus.LOADED);
    PlantTripLine line = new PlantTripLine();
    line.setProductId(1L);
    line.setQtyLifted(5);
    line.setQtyDelivered(0);
    line.setQtyEmpties(0);
    trip.addLine(line);
    when(trips.findFirstByHelperIdAndStatusOrderByStartedAtDesc(5L, PlantTripStatus.LOADED))
        .thenReturn(Optional.of(trip));
    List<Object[]> visitSums = new java.util.ArrayList<>();
    visitSums.add(new Object[] {1L, 3L, 1L});
    when(visits.sumGivenEmptyByProductSince(eq(5L), any())).thenReturn(visitSums);
    when(trips.save(trip)).thenReturn(trip);
    when(users.findAllById(any())).thenReturn(List.of(user(5L)));
    when(products.findAllById(any())).thenReturn(List.of(product(1L, "Jar", 5)));
    assertEquals(3, service.openMine().lines().get(0).qtyDelivered());
  }

  @Test
  void createOutOfStock() {
    when(users.findById(5L)).thenReturn(Optional.of(user(5L)));
    when(trips.findFirstByHelperIdAndStatusOrderByStartedAtDesc(5L, PlantTripStatus.LOADED))
        .thenReturn(Optional.empty());
    when(products.findById(1L)).thenReturn(Optional.of(product(1L, "Jar", 0)));
    var req =
        new CreateTripRequest(5L, null, null, List.of(new TripLineRequest(1L, 2, null, null, null, null)));
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createRejectsEmptyProductList() {
    when(users.findById(5L)).thenReturn(Optional.of(user(5L)));
    when(trips.findFirstByHelperIdAndStatusOrderByStartedAtDesc(5L, PlantTripStatus.LOADED))
        .thenReturn(Optional.empty());
    var req = new CreateTripRequest(5L, null, null, List.of());
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void closeReturnsStockToPlant() {
    PlantTrip trip = new PlantTrip();
    org.springframework.test.util.ReflectionTestUtils.setField(trip, "id", 3L);
    trip.setHelperId(5L);
    trip.setStatus(PlantTripStatus.LOADED);
    PlantTripLine line = new PlantTripLine();
    line.setProductId(1L);
    line.setQtyLifted(4);
    trip.addLine(line);
    when(trips.findById(3L)).thenReturn(Optional.of(trip));
    Product p = product(1L, "Jar", 2);
    when(products.findById(1L)).thenReturn(Optional.of(p));
    when(trips.save(trip)).thenReturn(trip);
    when(users.findAllById(any())).thenReturn(List.of(user(5L)));
    when(products.findAllById(any())).thenReturn(List.of(p));
    var req =
        new CloseTripRequest(
            "ok", List.of(new TripLineRequest(1L, 2, 1, 2, 0, null)));
    assertNotNull(service.close(3L, req));
    assertEquals(4, p.getStock());
  }

  @Test
  void closeForbiddenForOtherHelper() {
    PlantTrip trip = new PlantTrip();
    trip.setHelperId(9L);
    trip.setStatus(PlantTripStatus.LOADED);
    when(trips.findById(1L)).thenReturn(Optional.of(trip));
    var req = new CloseTripRequest(null, List.of(new TripLineRequest(1L, 0, 0, 0, 0, null)));
    assertThrows(ApiException.class, () -> service.close(1L, req));
  }

  @Test
  void adminCanCreateTripForHelper() {
    SecurityTestSupport.authenticate(SecurityTestSupport.admin());
    when(users.findById(5L)).thenReturn(Optional.of(user(5L)));
    when(trips.findFirstByHelperIdAndStatusOrderByStartedAtDesc(5L, PlantTripStatus.LOADED))
        .thenReturn(Optional.empty());
    Product p = product(1L, "Jar", 5);
    when(products.findById(1L)).thenReturn(Optional.of(p));
    when(trips.save(any(PlantTrip.class))).thenAnswer(inv -> {
      PlantTrip t = inv.getArgument(0);
      org.springframework.test.util.ReflectionTestUtils.setField(t, "id", 11L);
      t.setHelperId(5L);
      t.setStartedAt(Instant.now());
      return t;
    });
    when(users.findAllById(any())).thenReturn(List.of(user(5L)));
    when(products.findAllById(any())).thenReturn(List.of(p));
    var req =
        new CreateTripRequest(5L, null, "n", List.of(new TripLineRequest(1L, 2, 0, 0, 0, null)));
    assertEquals(11L, service.create(req).id());
    verify(trips).save(any(PlantTrip.class));
  }

  @Test
  void closeAlreadyClosedRejected() {
    PlantTrip trip = new PlantTrip();
    org.springframework.test.util.ReflectionTestUtils.setField(trip, "id", 1L);
    trip.setHelperId(5L);
    trip.setStatus(PlantTripStatus.CLOSED);
    when(trips.findById(1L)).thenReturn(Optional.of(trip));
    var req =
        new CloseTripRequest(
            null, List.of(new TripLineRequest(1L, 0, 0, 1, 0, null)));
    assertThrows(ApiException.class, () -> service.close(1L, req));
  }

  private static Product product(Long id, String name, int stock) {
    Product p = new Product();
    p.setId(id);
    p.setName(name);
    p.setCode("jar".equalsIgnoreCase(name) ? "jar" : name);
    p.setStock(stock);
    return p;
  }

  private static User user(Long id) {
    User u = new User();
    u.setId(id);
    u.setName("H");
    u.setRole(UserRole.HELPER);
    u.setStatus(UserStatus.ACTIVE);
    return u;
  }
}