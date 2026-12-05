package com.pacificaqua.user;

import com.pacificaqua.common.PageResponse;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.user.EmployeeDtos.EmployeeRequest;
import com.pacificaqua.user.EmployeeDtos.EmployeeResponse;
import com.pacificaqua.user.EmployeeDtos.ResetPasswordRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/employees")
public class EmployeeController {
  private final EmployeeService service;

  public EmployeeController(EmployeeService service) {
    this.service = service;
  }

  /**
   * Full list when {@code page} is omitted.
   * Paginated {@link PageResponse} when {@code page} is provided (Employees page).
   */
  @GetMapping
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public ResponseEntity<?> list(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) UserRole role,
      @RequestParam(required = false) UserStatus status,
      @RequestParam(required = false) Integer page,
      @RequestParam(required = false) Integer size) {
    if (page != null) {
      int sz = size == null ? 10 : size;
      return ResponseEntity.ok(service.listPage(q, role, status, page, sz));
    }
    return ResponseEntity.ok(service.list(q, role, status));
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public EmployeeResponse create(@Valid @RequestBody EmployeeRequest request) {
    return service.create(request);
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public EmployeeResponse update(@PathVariable Long id, @Valid @RequestBody EmployeeRequest request) {
    return service.update(id, request);
  }

  /** Admin sets a new password — current password is not required. */
  @PostMapping("/{id}/reset-password")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN')")
  public EmployeeResponse resetPassword(
      @PathVariable Long id, @Valid @RequestBody ResetPasswordRequest request) {
    return service.resetPassword(id, request.password());
  }

  @PostMapping("/{id}/deactivate")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public EmployeeResponse deactivate(@PathVariable Long id) {
    return service.setStatus(id, UserStatus.INACTIVE);
  }

  @PostMapping("/{id}/activate")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public EmployeeResponse activate(@PathVariable Long id) {
    return service.setStatus(id, UserStatus.ACTIVE);
  }

  @GetMapping("/helpers")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT','HELPER')")
  public List<EmployeeResponse> helpers() {
    return service.listActiveHelpers();
  }

  @PatchMapping("/{id}/status")
  @PreAuthorize("hasAnyRole('SUPERADMIN','ADMIN','ACCOUNTANT')")
  public EmployeeResponse patchStatus(@PathVariable Long id, @RequestBody Map<String, String> body) {
    return service.setStatus(id, UserStatus.valueOf(body.get("status")));
  }
}
