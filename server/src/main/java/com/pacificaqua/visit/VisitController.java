package com.pacificaqua.visit;

import com.pacificaqua.common.PageResponse;
import com.pacificaqua.domain.enums.PaymentStatus;
import com.pacificaqua.visit.VisitDtos.*;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/visits")
@PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT','HELPER')")
public class VisitController {
  private final VisitService service;

  public VisitController(VisitService service) {
    this.service = service;
  }

  @GetMapping
  public PageResponse<VisitResponse> list(
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) PaymentStatus status,
      @RequestParam(required = false) String area,
      @RequestParam(required = false) Long helperId,
      @RequestParam(required = false) Long tripId,
      @RequestParam(required = false) Long productId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.list(from, to, q, status, area, helperId, tripId, productId, page, size);
  }

  @GetMapping("/{id}")
  public VisitResponse get(@PathVariable Long id) {
    return service.get(id);
  }

  @GetMapping("/{id}/audits")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public List<VisitAuditResponse> audits(@PathVariable Long id) {
    return service.audits(id);
  }

  @PostMapping
  public VisitResponse create(@Valid @RequestBody CreateVisitRequest request) {
    return service.create(request);
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public VisitResponse update(@PathVariable Long id, @Valid @RequestBody UpdateVisitRequest request) {
    return service.update(id, request);
  }

  @PostMapping("/{id}/payments")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT','HELPER')")
  public VisitResponse pay(@PathVariable Long id, @Valid @RequestBody PaymentRequest request) {
    return service.addPayment(id, request);
  }

  @PostMapping("/{id}/void")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public VisitResponse voidVisit(@PathVariable Long id, @Valid @RequestBody VoidRequest request) {
    return service.voidVisit(id, request);
  }
}
