package com.pacificaqua.plant;

import com.pacificaqua.plant.PlantDtos.*;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/plant-trips")
@PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT','HELPER')")
public class PlantController {
  private final PlantService service;

  public PlantController(PlantService service) {
    this.service = service;
  }

  @GetMapping
  public List<TripResponse> list(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    return service.list(from, to);
  }

  @GetMapping("/summary")
  public PlantSummary summary() {
    return service.summary();
  }

  @GetMapping("/mine/open")
  public ResponseEntity<TripResponse> openMine() {
    TripResponse open = service.openMine();
    return open == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(open);
  }

  @PostMapping
  public TripResponse create(@Valid @RequestBody CreateTripRequest request) {
    return service.create(request);
  }

  @PostMapping("/{id}/close")
  public TripResponse close(@PathVariable Long id, @Valid @RequestBody CloseTripRequest request) {
    return service.close(id, request);
  }
}
