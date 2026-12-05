package com.pacificaqua.rolling;

import com.pacificaqua.rolling.RollingDtos.*;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/rollings")
public class RollingController {
  private final RollingService service;

  public RollingController(RollingService service) {
    this.service = service;
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT','HELPER')")
  public List<RollingSummaryResponse> list() {
    return service.list();
  }

  @GetMapping("/mine/next-stop")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','HELPER')")
  public ResponseEntity<?> nextStop() {
    return service
        .nextStopForMe()
        .<ResponseEntity<?>>map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.ok(Map.of("message", "No rolling assigned today")));
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT','HELPER')")
  public RollingDetailResponse get(@PathVariable Long id) {
    return service.get(id);
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public RollingDetailResponse create(@Valid @RequestBody UpsertRollingRequest request) {
    return service.create(request);
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public RollingDetailResponse update(
      @PathVariable Long id, @Valid @RequestBody UpsertRollingRequest request) {
    return service.update(id, request);
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public ResponseEntity<Void> delete(@PathVariable Long id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/{id}/refresh-leftover-orders")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public RollingDetailResponse refreshLeftover(@PathVariable Long id) {
    return service.refreshLeftoverOrders(id);
  }

  @PutMapping("/{id}/stops/order")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public RollingDetailResponse reorder(
      @PathVariable Long id, @Valid @RequestBody ReorderStopsRequest request) {
    return service.reorderStops(id, request);
  }

  @PostMapping("/{id}/sessions/load")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','HELPER')")
  public SessionResponse load(
      @PathVariable Long id, @Valid @RequestBody LoadSessionRequest request) {
    return service.loadSession(id, request);
  }

  @PostMapping("/sessions/{sessionId}/lock")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','HELPER')")
  public SessionResponse acquireLock(@PathVariable Long sessionId) {
    return service.acquireLoadLock(sessionId);
  }

  @PostMapping("/sessions/{sessionId}/unlock")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','HELPER')")
  public SessionResponse releaseLock(@PathVariable Long sessionId) {
    return service.releaseLoadLock(sessionId);
  }

  @PostMapping("/sessions/{sessionId}/close")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','HELPER')")
  public SessionResponse close(
      @PathVariable Long sessionId, @Valid @RequestBody CloseSessionRequest request) {
    return service.closeSession(sessionId, request);
  }

  @GetMapping("/customers/{customerId}/daily-lines")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT','HELPER')")
  public List<DailyLineResponse> getDaily(@PathVariable Long customerId) {
    return service.getCustomerDailyLines(customerId);
  }

  @PutMapping("/customers/{customerId}/daily-lines")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public List<DailyLineResponse> setDaily(
      @PathVariable Long customerId, @Valid @RequestBody SetDailyLinesRequest request) {
    return service.setCustomerDailyLines(customerId, request);
  }
}
