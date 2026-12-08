package com.pacificaqua.customer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.common.PageResponse;
import com.pacificaqua.customer.CustomerDtos.CustomerRequest;
import com.pacificaqua.customer.CustomerDtos.CustomerResponse;
import com.pacificaqua.customer.CustomerDtos.CustomerSyncMeta;
import com.pacificaqua.domain.enums.CustomerType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CustomerControllerTest {

  @Mock CustomerService service;
  @InjectMocks CustomerController controller;

  @Test
  void syncMetaDelegates() {
    CustomerSyncMeta meta =
        new CustomerSyncMeta(Instant.parse("2025-01-01T00:00:00Z"), Instant.EPOCH, 3L);
    when(service.syncMeta()).thenReturn(meta);
    assertEquals(meta, controller.syncMeta());
  }

  @Test
  void listWithoutPageReturnsFullList() {
    List<CustomerResponse> list = List.of();
    when(service.list("q", "due")).thenReturn(list);
    ResponseEntity<?> res = controller.list("q", "due", null, null, null, null);
    assertEquals(HttpStatus.OK, res.getStatusCode());
    assertSame(list, res.getBody());
  }

  @Test
  void listWithPageUsesDefaultSize() {
    PageResponse<CustomerResponse> page = new PageResponse<>(List.of(), 0, 20, 0, 0);
    when(service.listPage("q", null, 1, 20, "name", "asc")).thenReturn(page);
    ResponseEntity<?> res = controller.list("q", null, 1, null, "name", "asc");
    assertSame(page, res.getBody());
  }

  @Test
  void getCreateUpdateDeleteDelegate() {
    CustomerResponse one =
        new CustomerResponse(
            1L,
            "C",
            "9000",
            null,
            CustomerType.RETAIL,
            null,
            null,
            null,
            null,
            null,
            BigDecimal.ZERO,
            Instant.EPOCH);
    CustomerRequest req =
        new CustomerRequest("C", "9000", null, CustomerType.RETAIL, null, null, null, null);
    when(service.get(1L)).thenReturn(one);
    when(service.create(req)).thenReturn(one);
    when(service.update(1L, req)).thenReturn(one);

    assertEquals(one, controller.get(1L));
    assertEquals(one, controller.create(req));
    assertEquals(one, controller.update(1L, req));
    controller.delete(1L);
    verify(service).remove(1L);
  }
}