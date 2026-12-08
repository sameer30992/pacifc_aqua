package com.pacificaqua.visit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pacificaqua.common.PageResponse;
import com.pacificaqua.domain.enums.PaymentStatus;
import com.pacificaqua.visit.VisitDtos.CreateVisitRequest;
import com.pacificaqua.visit.VisitDtos.PaymentRequest;
import com.pacificaqua.visit.VisitDtos.UpdateVisitRequest;
import com.pacificaqua.visit.VisitDtos.VisitAuditResponse;
import com.pacificaqua.visit.VisitDtos.VisitResponse;
import com.pacificaqua.visit.VisitDtos.VoidRequest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class VisitControllerTest {

  @Mock VisitService service;
  @InjectMocks VisitController controller;

  @Test
  void listDelegates() {
    PageResponse<VisitResponse> page = new PageResponse<>(List.of(), 0, 20, 0, 0);
    when(service.list("f", "t", "q", PaymentStatus.PAID, "area", 1L, 2L, 3L, 0, 20))
        .thenReturn(page);
    assertEquals(page, controller.list("f", "t", "q", PaymentStatus.PAID, "area", 1L, 2L, 3L, 0, 20));
  }

  @Test
  void crudAndPaymentsDelegate() {
    VisitResponse visit = mock(VisitResponse.class);
    when(service.get(9L)).thenReturn(visit);
    when(service.audits(9L)).thenReturn(List.<VisitAuditResponse>of());
    CreateVisitRequest create = mock(CreateVisitRequest.class);
    UpdateVisitRequest update = mock(UpdateVisitRequest.class);
    PaymentRequest pay = mock(PaymentRequest.class);
    VoidRequest voidReq = mock(VoidRequest.class);
    when(service.create(create)).thenReturn(visit);
    when(service.update(9L, update)).thenReturn(visit);
    when(service.addPayment(9L, pay)).thenReturn(visit);
    when(service.voidVisit(9L, voidReq)).thenReturn(visit);

    assertEquals(visit, controller.get(9L));
    assertEquals(List.of(), controller.audits(9L));
    assertEquals(visit, controller.create(create));
    assertEquals(visit, controller.update(9L, update));
    assertEquals(visit, controller.pay(9L, pay));
    assertEquals(visit, controller.voidVisit(9L, voidReq));
  }

}