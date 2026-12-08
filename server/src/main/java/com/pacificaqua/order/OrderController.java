package com.pacificaqua.order;

import com.pacificaqua.domain.enums.OrderStatus;
import com.pacificaqua.order.OrderDtos.*;
import com.pacificaqua.visit.VisitDtos.VisitResponse;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/orders")
public class OrderController {
  private final OrderService service;

  public OrderController(OrderService service) {
    this.service = service;
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public List<OrderResponse> list(
      @RequestParam(required = false) OrderStatus status,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) Long customerId,
      @RequestParam(required = false) Long helperId,
      @RequestParam(required = false) Boolean unassigned,
      @RequestParam(required = false) Boolean dueToday) {
    return service.list(status, date, from, to, customerId, helperId, unassigned, dueToday);
  }

  @GetMapping("/address-suggestions")
  @PreAuthorize("hasAnyRole('HELPER','SUPERADMIN','ADMIN','ACCOUNTANT')")
  public List<AddressSuggestion> addressSuggestions(
      @RequestParam(required = false, defaultValue = "") String q,
      @RequestParam(required = false) Long customerId) {
    return service.addressSuggestions(q, customerId);
  }

  @GetMapping("/mine")
  @PreAuthorize("hasAnyRole('HELPER','SUPERADMIN','ADMIN','ACCOUNTANT')")
  public List<OrderResponse> mine(@RequestParam(required = false) OrderStatus status) {
    return service.mine(status);
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public OrderResponse create(@Valid @RequestBody CreateOrderRequest request) {
    return service.create(request);
  }

  @PostMapping("/field")
  @PreAuthorize("hasAnyRole('HELPER','SUPERADMIN','ADMIN')")
  public OrderResponse createField(@Valid @RequestBody FieldCreateOrderRequest request) {
    return service.createField(request);
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public OrderResponse update(@PathVariable Long id, @Valid @RequestBody CreateOrderRequest request) {
    return service.update(id, request);
  }

  @PostMapping("/{id}/cancel")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public OrderResponse cancel(@PathVariable Long id) {
    return service.cancel(id);
  }

  @PostMapping("/{id}/deliver")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT','HELPER')")
  public VisitResponse deliver(@PathVariable Long id, @Valid @RequestBody DeliverOrderRequest request) {
    return service.deliver(id, request);
  }
}
