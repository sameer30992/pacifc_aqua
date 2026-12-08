package com.pacificaqua.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.common.PageResponse;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.user.EmployeeDtos.EmployeeRequest;
import com.pacificaqua.user.EmployeeDtos.EmployeeResponse;
import com.pacificaqua.user.EmployeeDtos.ResetPasswordRequest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.ResponseEntity;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmployeeControllerTest {

  @Mock EmployeeService service;
  @InjectMocks EmployeeController controller;

  @Test
  void listWithoutPageReturnsFullList() {
    List<EmployeeResponse> list = List.of();
    when(service.list("q", UserRole.HELPER, UserStatus.ACTIVE)).thenReturn(list);
    ResponseEntity<?> res = controller.list("q", UserRole.HELPER, UserStatus.ACTIVE, null, null);
    assertSame(list, res.getBody());
  }

  @Test
  void listWithPageUsesDefaultSizeTen() {
    PageResponse<EmployeeResponse> page = new PageResponse<>(List.of(), 1, 10, 0, 0);
    when(service.listPage("q", null, UserStatus.ACTIVE, 2, 10)).thenReturn(page);
    ResponseEntity<?> res = controller.list("q", null, UserStatus.ACTIVE, 2, null);
    assertSame(page, res.getBody());
  }

  @Test
  void employeeMutationsDelegate() {
    EmployeeRequest req = mock(EmployeeRequest.class);
    EmployeeResponse emp = mock(EmployeeResponse.class);
    when(service.create(req)).thenReturn(emp);
    when(service.update(5L, req)).thenReturn(emp);
    when(service.resetPassword(5L, "new-pass-12")).thenReturn(emp);
    when(service.setStatus(5L, UserStatus.INACTIVE)).thenReturn(emp);
    when(service.setStatus(5L, UserStatus.ACTIVE)).thenReturn(emp);
    when(service.listActiveHelpers()).thenReturn(List.of(emp));

    assertEquals(emp, controller.create(req));
    assertEquals(emp, controller.update(5L, req));
    assertEquals(emp, controller.resetPassword(5L, new ResetPasswordRequest("new-pass-12")));
    assertEquals(emp, controller.deactivate(5L));
    assertEquals(emp, controller.activate(5L));
    assertEquals(List.of(emp), controller.helpers());
    assertEquals(
        emp, controller.patchStatus(5L, Map.of("status", UserStatus.INACTIVE.name())));
    verify(service, times(2)).setStatus(5L, UserStatus.INACTIVE);
    verify(service).setStatus(5L, UserStatus.ACTIVE);
  }
}