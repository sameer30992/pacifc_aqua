package com.pacificaqua.rolling;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.Customer;
import com.pacificaqua.domain.CustomerDailyLine;
import com.pacificaqua.domain.Order;
import com.pacificaqua.domain.OrderLine;
import com.pacificaqua.domain.Product;
import com.pacificaqua.domain.Rolling;
import com.pacificaqua.domain.RollingCrew;
import com.pacificaqua.domain.RollingSession;
import com.pacificaqua.domain.RollingSessionLine;
import com.pacificaqua.domain.RollingStop;
import com.pacificaqua.domain.User;
import com.pacificaqua.domain.enums.OrderStatus;
import com.pacificaqua.domain.enums.RollingSessionStatus;
import com.pacificaqua.domain.enums.RollingType;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.repo.CustomerDailyLineRepository;
import com.pacificaqua.repo.CustomerRepository;
import com.pacificaqua.repo.OrderRepository;
import com.pacificaqua.repo.ProductRepository;
import com.pacificaqua.repo.RollingCrewRepository;
import com.pacificaqua.repo.RollingRepository;
import com.pacificaqua.repo.RollingSessionRepository;
import com.pacificaqua.repo.RollingStopRepository;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.repo.VisitRepository;
import com.pacificaqua.rolling.RollingDtos.CloseSessionRequest;
import com.pacificaqua.rolling.RollingDtos.CrewRequest;
import com.pacificaqua.rolling.RollingDtos.DailyLineRequest;
import com.pacificaqua.rolling.RollingDtos.LoadSessionRequest;
import com.pacificaqua.rolling.RollingDtos.ReorderStopsRequest;
import com.pacificaqua.rolling.RollingDtos.SessionLineRequest;
import com.pacificaqua.rolling.RollingDtos.SetDailyLinesRequest;
import com.pacificaqua.rolling.RollingDtos.StopRequest;
import com.pacificaqua.rolling.RollingDtos.UpsertRollingRequest;
import com.pacificaqua.test.SecurityTestSupport;
import java.time.LocalDate;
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
class RollingServiceTest {

  @Mock RollingRepository rollings;
  @Mock RollingStopRepository stops;
  @Mock RollingCrewRepository crews;
  @Mock RollingSessionRepository sessions;
  @Mock CustomerDailyLineRepository dailyLines;
  @Mock CustomerRepository customers;
  @Mock UserRepository users;
  @Mock ProductRepository products;
  @Mock OrderRepository orders;
  @Mock VisitRepository visits;

  @InjectMocks RollingService service;

  @BeforeEach
  void deskAuth() {
    SecurityTestSupport.authenticate(SecurityTestSupport.admin());
  }

  @AfterEach
  void clear() {
    SecurityTestSupport.clear();
  }

  @Test
  void listActiveRollings() {
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findByActiveTrueOrderByNameAsc()).thenReturn(List.of(r));
    RollingStop s1 = stop(10L, 1L, 20L, 0);
    RollingStop s2 = stop(11L, 1L, 21L, 1);
    when(stops.findByRollingIdInOrderByRollingIdAscSortOrderAscIdAsc(any()))
        .thenReturn(List.of(s1, s2));
    when(visits.findVisitedCustomerIdsForRollings(any(), any(), any()))
        .thenReturn(List.<Object[]>of(new Object[] {1L, 20L}));
    RollingSession session = new RollingSession();
    session.setRollingId(1L);
    session.setStatus(RollingSessionStatus.LOADED);
    when(sessions.findByRollingIdInAndSessionDate(any(), any())).thenReturn(List.of(session));
    when(crews.findCrewCandidatesForRollings(any(), any()))
        .thenReturn(List.of(crew(1L, 3L, 8L)));
    when(users.findAllById(any())).thenReturn(List.of(fieldUser(3L), fieldUser(8L)));
    var summaries = service.list();
    assertEquals(1, summaries.size());
    assertEquals(2, summaries.get(0).stopCount());
    assertEquals(1, summaries.get(0).doneToday());
    assertEquals(1, summaries.get(0).pendingToday());
    assertEquals("LOADED", summaries.get(0).sessionStatus());
    assertEquals(3L, summaries.get(0).crew().driverUserId());
    assertEquals(8L, summaries.get(0).crew().helperUserId());
  }

  @Test
  void listActiveRollingsEmpty() {
    when(rollings.findByActiveTrueOrderByNameAsc()).thenReturn(List.of());
    assertEquals(0, service.list().size());
  }

  @Test
  void getNotFound() {
    when(rollings.findById(2L)).thenReturn(Optional.empty());
    assertThrows(ApiException.class, () -> service.get(2L));
  }

  @Test
  void createRequiresDriver() {
    when(rollings.save(any(Rolling.class))).thenAnswer(inv -> {
      Rolling r = inv.getArgument(0);
      org.springframework.test.util.ReflectionTestUtils.setField(r, "id", 5L);
      return r;
    });
    when(rollings.existsByActiveTrueAndNameIgnoreCase(any())).thenReturn(false);
    var req =
        new UpsertRollingRequest("Route A", RollingType.STANDARD_DAILY, true, null, true, null, null);
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createStandardDaily() {
    when(rollings.existsByActiveTrueAndNameIgnoreCase("Route A")).thenReturn(false);
    when(rollings.save(any(Rolling.class))).thenAnswer(inv -> {
      Rolling r = inv.getArgument(0);
      org.springframework.test.util.ReflectionTestUtils.setField(r, "id", 10L);
      return r;
    });
    when(users.findById(3L)).thenReturn(Optional.of(fieldUser(3L)));
    when(stops.findByRollingIdOrderBySortOrderAscIdAsc(10L)).thenReturn(List.of());
    when(visits.findVisitedCustomerIdsForRolling(eq(10L), any(), any())).thenReturn(List.of());
    when(sessions.findByRollingIdAndSessionDate(eq(10L), any())).thenReturn(Optional.empty());
    when(crews.findCrewCandidates(eq(10L), any()))
        .thenReturn(List.of(crew(10L, 3L, null)));

    var req =
        new UpsertRollingRequest(
            "Route A",
            RollingType.STANDARD_DAILY,
            true,
            null,
            true,
            new CrewRequest(3L, null),
            List.of(new StopRequest(20L, 0)));
    when(customers.findById(20L)).thenReturn(Optional.of(customer(20L)));
    when(customers.findAllById(any())).thenReturn(List.of(customer(20L)));
    when(dailyLines.findByCustomerIdInOrderByIdAsc(any())).thenReturn(List.of());
    when(orders.search(any(), any(), any(), anyBoolean(), any(), any()))
        .thenAnswer(inv -> new java.util.ArrayList<>());

    assertEquals(10L, service.create(req).id());
    verify(stops).save(any(RollingStop.class));
  }

  @Test
  void deleteWithOpenSessionConflict() {
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(sessions.findFirstByRollingIdAndStatusOrderByStartedAtDesc(
            eq(1L), eq(RollingSessionStatus.LOADED)))
        .thenReturn(Optional.of(new RollingSession()));
    assertThrows(ApiException.class, () -> service.delete(1L));
  }

  @Test
  void refreshLeftoverOnlyNewOrders() {
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    assertThrows(ApiException.class, () -> service.refreshLeftoverOrders(1L));
  }

  @Test
  void reorderStopsUnknownId() {
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(stops.findByRollingIdOrderBySortOrderAscIdAsc(1L)).thenReturn(List.of());
    assertThrows(
        ApiException.class,
        () -> service.reorderStops(1L, new ReorderStopsRequest(List.of(99L))));
  }

  @Test
  void loadSessionRequiresQty() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    when(sessions.findByRollingIdAndSessionDate(eq(1L), any())).thenReturn(Optional.empty());
    var req = new LoadSessionRequest(null, null, List.of(new SessionLineRequest(1L, 0, 0, 0, 0, null)));
    assertThrows(ApiException.class, () -> service.loadSession(1L, req));
  }

  @Test
  void loadSessionDeductsPlantStock() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    when(sessions.findByRollingIdAndSessionDate(eq(1L), any())).thenReturn(Optional.empty());
    Product p = product(5L, 10);
    when(products.findById(5L)).thenReturn(Optional.of(p));
    when(products.findAllById(any())).thenReturn(List.of(p));
    when(sessions.save(any(RollingSession.class))).thenAnswer(inv -> {
      RollingSession s = inv.getArgument(0);
      org.springframework.test.util.ReflectionTestUtils.setField(s, "id", 100L);
      return s;
    });
    var req =
        new LoadSessionRequest(
            LocalDate.now(), "load", List.of(new SessionLineRequest(5L, 4, 0, 0, 0, null)));
    var resp = service.loadSession(1L, req);
    assertEquals(6, p.getStock());
    assertEquals(100L, resp.id());
  }

  @Test
  void acquireLoadLockWhenClosed() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    RollingSession session = new RollingSession();
    org.springframework.test.util.ReflectionTestUtils.setField(session, "id", 1L);
    session.setRollingId(1L);
    session.setStatus(RollingSessionStatus.CLOSED);
    when(sessions.findById(1L)).thenReturn(Optional.of(session));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    assertThrows(ApiException.class, () -> service.acquireLoadLock(1L));
  }

  @Test
  void closeSessionReturnsStock() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    RollingSession session = new RollingSession();
    org.springframework.test.util.ReflectionTestUtils.setField(session, "id", 2L);
    session.setRollingId(1L);
    session.setStatus(RollingSessionStatus.LOADED);
    RollingSessionLine line = new RollingSessionLine();
    line.setProductId(5L);
    line.setQtyLifted(5);
    session.addLine(line);
    when(sessions.findById(2L)).thenReturn(Optional.of(session));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    Product p = product(5L, 0);
    when(products.findById(5L)).thenReturn(Optional.of(p));
    when(sessions.save(session)).thenReturn(session);
    when(products.findById(5L)).thenReturn(Optional.of(p));
    var req =
        new CloseSessionRequest(
            "done", List.of(new SessionLineRequest(5L, 5, 2, 1, 0, null)));
    service.closeSession(2L, req);
    assertEquals(RollingSessionStatus.CLOSED, session.getStatus());
    assertEquals(1, p.getStock());
  }

  @Test
  void setAndGetDailyLines() {
    when(customers.findById(8L)).thenReturn(Optional.of(customer(8L)));
    when(products.findById(5L)).thenReturn(Optional.of(product(5L, 0)));
    com.pacificaqua.domain.CustomerDailyLine saved = new com.pacificaqua.domain.CustomerDailyLine();
    saved.setCustomerId(8L);
    saved.setProductId(5L);
    saved.setQty(2);
    when(dailyLines.findByCustomerIdOrderByIdAsc(8L)).thenReturn(List.of(saved));
    var lines =
        service.setCustomerDailyLines(
            8L, new SetDailyLinesRequest(List.of(new DailyLineRequest(5L, 2))));
    assertEquals(1, lines.size());
    assertEquals(2, lines.get(0).qty());
    verify(dailyLines).deleteByCustomerId(8L);
  }

  @Test
  void effectiveProductsMergesOrders() {
    when(dailyLines.findByCustomerIdOrderByIdAsc(8L)).thenReturn(List.of());
    when(orders.search(any(), any(), eq(8L), anyBoolean(), any(), any()))
        .thenAnswer(inv -> new java.util.ArrayList<>());
    when(products.findById(any())).thenReturn(Optional.of(product(5L, 0)));
    assertEquals(0, service.effectiveProducts(8L, LocalDate.now()).size());
  }

  @Test
  void getRollingDetailWithStopsAndOrders() {
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    RollingStop stop = stop(11L, 1L, 20L, 0);
    when(stops.findByRollingIdOrderBySortOrderAscIdAsc(1L)).thenReturn(List.of(stop));
    Customer c = customer(20L);
    c.setPhone("99");
    c.setCityArea("Area");
    when(customers.findAllById(any())).thenReturn(List.of(c));
    CustomerDailyLine dl = new CustomerDailyLine();
    dl.setCustomerId(20L);
    dl.setProductId(5L);
    dl.setQty(1);
    when(dailyLines.findByCustomerIdInOrderByIdAsc(any())).thenReturn(List.of(dl));
    Order o = orderWithLine(20L, 5L, 2);
    when(orders.search(any(), any(), any(), anyBoolean(), any(), any()))
        .thenAnswer(inv -> {
          OrderStatus st = inv.getArgument(0);
          return st == OrderStatus.PENDING ? new java.util.ArrayList<>(List.of(o)) : new java.util.ArrayList<>();
        });
    when(products.findAllById(any())).thenReturn(List.of(product(5L, 0)));
    when(visits.findVisitedCustomerIdsForRolling(eq(1L), any(), any())).thenReturn(List.of());
    when(sessions.findByRollingIdAndSessionDate(eq(1L), any())).thenReturn(Optional.empty());
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    when(users.findById(3L)).thenReturn(Optional.of(fieldUser(3L)));
    var detail = service.get(1L);
    assertEquals(1, detail.stops().size());
    assertEquals(3, detail.stops().get(0).mergedForDate().get(0).qty());
  }

  @Test
  void helperOnCrewCanViewRolling() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    stubEmptyDetail(1L);
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    assertNotNull(service.get(1L));
  }

  @Test
  void helperNotOnCrewForbidden() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(99L));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    assertThrows(ApiException.class, () -> service.get(1L));
  }

  @Test
  void helperCannotCreateRolling() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    var req =
        new UpsertRollingRequest(
            "X", RollingType.STANDARD_DAILY, true, null, true, new CrewRequest(3L, null), null);
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createRejectsDuplicateName() {
    when(rollings.existsByActiveTrueAndNameIgnoreCase("Route A")).thenReturn(true);
    var req =
        new UpsertRollingRequest(
            "Route A", RollingType.STANDARD_DAILY, true, null, true, new CrewRequest(3L, null), null);
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createRejectsHelperSameAsDriver() {
    when(rollings.existsByActiveTrueAndNameIgnoreCase(any())).thenReturn(false);
    when(rollings.save(any(Rolling.class))).thenAnswer(inv -> {
      Rolling r = inv.getArgument(0);
      ReflectionTestUtils.setField(r, "id", 1L);
      return r;
    });
    when(users.findById(3L)).thenReturn(Optional.of(fieldUser(3L)));
    var req =
        new UpsertRollingRequest(
            "Route", RollingType.STANDARD_DAILY, true, null, true, new CrewRequest(3L, 3L), null);
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createRejectsNonFieldDriver() {
    User desk = fieldUser(4L);
    desk.setRole(UserRole.ACCOUNTANT);
    when(rollings.existsByActiveTrueAndNameIgnoreCase(any())).thenReturn(false);
    when(rollings.save(any(Rolling.class))).thenAnswer(inv -> {
      Rolling r = inv.getArgument(0);
      ReflectionTestUtils.setField(r, "id", 1L);
      return r;
    });
    when(users.findById(4L)).thenReturn(Optional.of(desk));
    var req =
        new UpsertRollingRequest(
            "Route", RollingType.STANDARD_DAILY, true, null, true, new CrewRequest(4L, null), null);
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void updateRollingAndReorderStops() {
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(rollings.existsByActiveTrueAndNameIgnoreCaseAndIdNot(any(), eq(1L))).thenReturn(false);
    when(rollings.save(r)).thenReturn(r);
    when(users.findById(3L)).thenReturn(Optional.of(fieldUser(3L)));
    RollingStop s1 = stop(1L, 1L, 20L, 0);
    RollingStop s2 = stop(2L, 1L, 21L, 1);
    when(stops.findByRollingIdOrderBySortOrderAscIdAsc(1L)).thenReturn(new java.util.ArrayList<>(List.of(s1, s2)));
    stubEmptyDetailExtras(1L);
    when(customers.findById(any())).thenReturn(Optional.of(customer(20L)));
    var update =
        new UpsertRollingRequest(
            "Updated",
            RollingType.STANDARD_DAILY,
            true,
            null,
            true,
            new CrewRequest(3L, null),
            List.of(new StopRequest(20L, 0)));
    service.update(1L, update);
  }

  @Test
  void reorderStopsSuccess() {
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    RollingStop s1 = stop(1L, 1L, 20L, 0);
    RollingStop s2 = stop(2L, 1L, 21L, 1);
    stubEmptyDetailExtras(1L);
    when(stops.findByRollingIdOrderBySortOrderAscIdAsc(1L))
        .thenReturn(new java.util.ArrayList<>(List.of(s1, s2)));
    service.reorderStops(1L, new ReorderStopsRequest(List.of(2L, 1L)));
    assertEquals(0, s2.getSortOrder());
    assertEquals(1, s1.getSortOrder());
  }

  @Test
  void deleteInactiveNoOp() {
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    r.setActive(false);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    service.delete(1L);
  }

  @Test
  void deleteSoftWhenNoOpenSession() {
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(sessions.findFirstByRollingIdAndStatusOrderByStartedAtDesc(
            eq(1L), eq(RollingSessionStatus.LOADED)))
        .thenReturn(Optional.empty());
    when(rollings.save(r)).thenReturn(r);
    service.delete(1L);
    assertFalse(r.isActive());
  }

  @Test
  void refreshLeftoverOrdersPopulatesStops() {
    Rolling r = rolling(1L, RollingType.NEW_ORDERS);
    r.setForDate(LocalDate.now());
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(stops.findCustomerIdsOnActiveStandardDaily()).thenReturn(List.of(100L));
    Order o = orderWithLine(200L, 5L, 1);
    when(orders.search(any(), any(), any(), anyBoolean(), any(), any()))
        .thenAnswer(inv -> new java.util.ArrayList<>(List.of(o)));
    when(stops.save(any(RollingStop.class))).thenAnswer(inv -> inv.getArgument(0));
    stubEmptyDetailExtras(1L);
    service.refreshLeftoverOrders(1L);
    verify(stops).deleteByRollingId(1L);
  }

  @Test
  void loadSessionInsufficientStock() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    when(sessions.findByRollingIdAndSessionDate(eq(1L), any())).thenReturn(Optional.empty());
    Product low = product(5L, 1);
    when(products.findById(5L)).thenReturn(Optional.of(low));
    when(products.findAllById(any())).thenReturn(List.of(low));
    var req =
        new LoadSessionRequest(
            LocalDate.now(), null, List.of(new SessionLineRequest(5L, 5, 0, 0, 0, null)));
    assertThrows(ApiException.class, () -> service.loadSession(1L, req));
  }

  @Test
  void loadSessionReopenAfterCloseClearsLock() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    RollingSession session = new RollingSession();
    ReflectionTestUtils.setField(session, "id", 50L);
    session.setRollingId(1L);
    session.setStatus(RollingSessionStatus.CLOSED);
    when(sessions.findByRollingIdAndSessionDate(eq(1L), any())).thenReturn(Optional.of(session));
    Product p = product(5L, 10);
    when(products.findById(5L)).thenReturn(Optional.of(p));
    when(products.findAllById(any())).thenReturn(List.of(p));
    when(sessions.save(any(RollingSession.class))).thenAnswer(inv -> inv.getArgument(0));
    var req =
        new LoadSessionRequest(
            LocalDate.now(), "again", List.of(new SessionLineRequest(5L, 2, 0, 0, 0, null)));
    var resp = service.loadSession(1L, req);
    assertEquals(RollingSessionStatus.LOADED, session.getStatus());
    assertEquals(8, p.getStock());
    assertNotNull(resp);
  }

  @Test
  void loadSessionReloadRestoresPreviousLift() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    RollingSession session = new RollingSession();
    ReflectionTestUtils.setField(session, "id", 60L);
    session.setRollingId(1L);
    session.setStatus(RollingSessionStatus.LOADED);
    RollingSessionLine existing = new RollingSessionLine();
    existing.setProductId(5L);
    existing.setQtyLifted(3);
    session.addLine(existing);
    when(sessions.findByRollingIdAndSessionDate(eq(1L), any())).thenReturn(Optional.of(session));
    Product p = product(5L, 4);
    when(products.findById(5L)).thenReturn(Optional.of(p));
    when(products.findAllById(any())).thenReturn(List.of(p));
    when(sessions.save(any(RollingSession.class))).thenAnswer(inv -> inv.getArgument(0));
    when(sessions.saveAndFlush(session)).thenReturn(session);
    var req =
        new LoadSessionRequest(
            LocalDate.now(), null, List.of(new SessionLineRequest(5L, 2, 0, 0, 0, null)));
    service.loadSession(1L, req);
    assertEquals(5, p.getStock());
  }

  @Test
  void loadSessionLockHeldByPartner() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, 8L)));
    RollingSession session = new RollingSession();
    session.setRollingId(1L);
    session.setStatus(RollingSessionStatus.LOADED);
    session.setLoadLockUserId(8L);
    when(sessions.findByRollingIdAndSessionDate(eq(1L), any())).thenReturn(Optional.of(session));
    when(users.findById(8L)).thenReturn(Optional.of(fieldUser(8L)));
    var req =
        new LoadSessionRequest(
            LocalDate.now(), null, List.of(new SessionLineRequest(5L, 1, 0, 0, 0, null)));
    assertThrows(ApiException.class, () -> service.loadSession(1L, req));
  }

  @Test
  void acquireAndReleaseLoadLock() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    RollingSession session = new RollingSession();
    ReflectionTestUtils.setField(session, "id", 70L);
    session.setRollingId(1L);
    session.setStatus(RollingSessionStatus.LOADED);
    when(sessions.findById(70L)).thenReturn(Optional.of(session));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    when(sessions.save(session)).thenReturn(session);
    service.acquireLoadLock(70L);
    service.releaseLoadLock(70L);
    assertNull(session.getLoadLockUserId());
  }

  @Test
  void acquireLoadLockHeldByOther() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    RollingSession session = new RollingSession();
    ReflectionTestUtils.setField(session, "id", 71L);
    session.setRollingId(1L);
    session.setStatus(RollingSessionStatus.LOADED);
    session.setLoadLockUserId(8L);
    when(sessions.findById(71L)).thenReturn(Optional.of(session));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    when(users.findById(8L)).thenReturn(Optional.of(fieldUser(8L)));
    assertThrows(ApiException.class, () -> service.acquireLoadLock(71L));
  }

  @Test
  void releaseLoadLockForbiddenForNonHolder() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    RollingSession session = new RollingSession();
    ReflectionTestUtils.setField(session, "id", 72L);
    session.setRollingId(1L);
    session.setStatus(RollingSessionStatus.LOADED);
    session.setLoadLockUserId(8L);
    when(sessions.findById(72L)).thenReturn(Optional.of(session));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    assertThrows(ApiException.class, () -> service.releaseLoadLock(72L));
  }

  @Test
  void closeSessionAlreadyClosed() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    RollingSession session = new RollingSession();
    ReflectionTestUtils.setField(session, "id", 80L);
    session.setRollingId(1L);
    session.setStatus(RollingSessionStatus.CLOSED);
    when(sessions.findById(80L)).thenReturn(Optional.of(session));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    assertThrows(
        ApiException.class,
        () -> service.closeSession(80L, new CloseSessionRequest(null, List.of())));
  }

  @Test
  void findOpenSessionForUserReturnsLoaded() {
    when(crews.findByUserForDay(eq(3L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    RollingSession open = new RollingSession();
    open.setStatus(RollingSessionStatus.LOADED);
    when(sessions.findFirstByRollingIdAndStatusOrderByStartedAtDesc(
            eq(1L), eq(RollingSessionStatus.LOADED)))
        .thenReturn(Optional.of(open));
    assertTrue(service.findOpenSessionForUser(3L).isPresent());
  }

  @Test
  void nextStopForMeReturnsNextCustomer() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    when(crews.findByUserForDay(eq(3L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    RollingStop stop = stop(5L, 1L, 30L, 0);
    when(stops.findByRollingIdOrderBySortOrderAscIdAsc(1L)).thenReturn(List.of(stop));
    when(visits.findVisitedCustomerIdsForRolling(eq(1L), any(), any())).thenReturn(List.of());
    when(customers.findById(30L)).thenReturn(Optional.of(customer(30L)));
    when(dailyLines.findByCustomerIdOrderByIdAsc(30L)).thenReturn(List.of());
    when(orders.search(any(), any(), eq(30L), anyBoolean(), any(), any()))
        .thenAnswer(inv -> new java.util.ArrayList<>());
    when(sessions.findFirstByRollingIdAndStatusOrderByStartedAtDesc(
            eq(1L), eq(RollingSessionStatus.LOADED)))
        .thenReturn(Optional.empty());
    var next = service.nextStopForMe();
    assertTrue(next.isPresent());
    assertEquals(30L, next.get().customerId());
  }

  @Test
  void nextStopForMeAllVisited() {
    SecurityTestSupport.authenticate(SecurityTestSupport.helper(3L));
    when(crews.findByUserForDay(eq(3L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    RollingStop stop = stop(5L, 1L, 30L, 0);
    when(stops.findByRollingIdOrderBySortOrderAscIdAsc(1L)).thenReturn(List.of(stop));
    when(visits.findVisitedCustomerIdsForRolling(eq(1L), any(), any())).thenReturn(List.of(30L));
    when(sessions.findFirstByRollingIdAndStatusOrderByStartedAtDesc(
            eq(1L), eq(RollingSessionStatus.LOADED)))
        .thenReturn(Optional.empty());
    var next = service.nextStopForMe();
    assertTrue(next.isPresent());
    assertNull(next.get().customerId());
  }

  @Test
  void getCustomerDailyLines() {
    when(customers.findById(8L)).thenReturn(Optional.of(customer(8L)));
    CustomerDailyLine dl = new CustomerDailyLine();
    dl.setCustomerId(8L);
    dl.setProductId(5L);
    dl.setQty(2);
    when(dailyLines.findByCustomerIdOrderByIdAsc(8L)).thenReturn(List.of(dl));
    when(products.findById(5L)).thenReturn(Optional.of(product(5L, 0)));
    assertEquals(1, service.getCustomerDailyLines(8L).size());
  }

  @Test
  void effectiveProductsMergesStandingAndOrders() {
    CustomerDailyLine dl = new CustomerDailyLine();
    dl.setProductId(5L);
    dl.setQty(1);
    when(dailyLines.findByCustomerIdOrderByIdAsc(8L)).thenReturn(List.of(dl));
    when(orders.search(any(), any(), eq(8L), anyBoolean(), any(), any()))
        .thenAnswer(
            inv -> {
              if (inv.getArgument(0) == OrderStatus.PENDING) {
                return new java.util.ArrayList<>(List.of(orderWithLine(8L, 5L, 2)));
              }
              return new java.util.ArrayList<>();
            });
    when(products.findById(5L)).thenReturn(Optional.of(product(5L, 0)));
    assertEquals(3, service.effectiveProducts(8L, LocalDate.now()).get(0).qty());
  }

  @Test
  void insertCustomerStopPutsAmongActive() {
    Rolling r = rolling(1L, RollingType.STANDARD_DAILY);
    when(rollings.findById(1L)).thenReturn(Optional.of(r));
    when(customers.findById(99L)).thenReturn(Optional.of(customer(99L)));
    when(visits.findVisitedCustomerIdsForRolling(eq(1L), any(), any())).thenReturn(List.of(10L));
    RollingStop done = stop(1L, 1L, 10L, 0);
    RollingStop active = stop(2L, 1L, 11L, 1);
    when(stops.findByRollingIdOrderBySortOrderAscIdAsc(1L)).thenReturn(List.of(done, active));
    stubEmptyDetailExtras(1L);
    when(crews.findCrewCandidates(eq(1L), any())).thenReturn(List.of(crew(1L, 3L, null)));

    service.insertCustomerStop(1L, 99L, 0);
    verify(stops, org.mockito.Mockito.atLeastOnce()).save(any(RollingStop.class));
  }

  @Test
  void pruneCustomerStopsWhenNoPending() {
    when(orders.search(eq(OrderStatus.PENDING), any(), eq(5L), anyBoolean(), any(), any()))
        .thenReturn(List.of());
    when(orders.search(eq(OrderStatus.DELAYED), any(), eq(5L), anyBoolean(), any(), any()))
        .thenReturn(List.of());
    RollingStop s = stop(9L, 1L, 5L, 0);
    when(stops.findActiveStopsForCustomer(5L)).thenReturn(List.of(s));
    when(stops.findByRollingIdOrderBySortOrderAscIdAsc(1L)).thenReturn(List.of());

    assertEquals(1, service.pruneCustomerStopsIfNoPendingOrders(5L, LocalDate.now()));
    verify(stops).delete(s);
  }

  @Test
  void pruneKeepsStopWhenOtherPendingExists() {
    Order other = new Order();
    other.setId(2L);
    other.setCustomerId(5L);
    other.setStatus(OrderStatus.PENDING);
    when(orders.search(eq(OrderStatus.PENDING), any(), eq(5L), anyBoolean(), any(), any()))
        .thenReturn(List.of(other));
    when(orders.search(eq(OrderStatus.DELAYED), any(), eq(5L), anyBoolean(), any(), any()))
        .thenReturn(List.of());

    assertEquals(0, service.pruneCustomerStopsIfNoPendingOrders(5L, LocalDate.now()));
    verify(stops, org.mockito.Mockito.never()).delete(any(RollingStop.class));
  }

  private void stubEmptyDetail(long rollingId) {
    when(stops.findByRollingIdOrderBySortOrderAscIdAsc(rollingId)).thenReturn(List.of());
    when(visits.findVisitedCustomerIdsForRolling(eq(rollingId), any(), any())).thenReturn(List.of());
    when(sessions.findByRollingIdAndSessionDate(eq(rollingId), any())).thenReturn(Optional.empty());
    when(orders.search(any(), any(), any(), anyBoolean(), any(), any()))
        .thenAnswer(inv -> new java.util.ArrayList<>());
    when(users.findById(3L)).thenReturn(Optional.of(fieldUser(3L)));
  }

  private void stubEmptyDetailExtras(long rollingId) {
    stubEmptyDetail(rollingId);
    when(dailyLines.findByCustomerIdInOrderByIdAsc(any())).thenReturn(List.of());
    when(customers.findAllById(any())).thenReturn(List.of());
    when(products.findAllById(any())).thenReturn(List.of());
  }

  private static RollingStop stop(long id, long rollingId, long customerId, int sort) {
    RollingStop s = new RollingStop();
    ReflectionTestUtils.setField(s, "id", id);
    s.setRollingId(rollingId);
    s.setCustomerId(customerId);
    s.setSortOrder(sort);
    return s;
  }

  private static Order orderWithLine(long customerId, long productId, int qty) {
    Order o = new Order();
    o.setCustomerId(customerId);
    o.setStatus(OrderStatus.PENDING);
    OrderLine line = new OrderLine();
    line.setProductId(productId);
    line.setQty(qty);
    o.addLine(line);
    return o;
  }

  private static Rolling rolling(Long id, RollingType type) {
    Rolling r = new Rolling();
    org.springframework.test.util.ReflectionTestUtils.setField(r, "id", id);
    r.setName("R" + id);
    r.setType(type);
    r.setActive(true);
    r.setRepeatDaily(true);
    return r;
  }

  private static User fieldUser(Long id) {
    User u = new User();
    u.setId(id);
    u.setName("Driver");
    u.setRole(UserRole.HELPER);
    u.setStatus(UserStatus.ACTIVE);
    return u;
  }

  private static RollingCrew crew(Long rollingId, Long driverId, Long helperId) {
    RollingCrew c = new RollingCrew();
    c.setRollingId(rollingId);
    c.setDriverUserId(driverId);
    c.setHelperUserId(helperId);
    return c;
  }

  private static Customer customer(Long id) {
    Customer c = new Customer();
    c.setId(id);
    c.setName("C" + id);
    return c;
  }

  private static Product product(Long id, int stock) {
    Product p = new Product();
    p.setId(id);
    p.setName("P");
    p.setStock(stock);
    return p;
  }
}