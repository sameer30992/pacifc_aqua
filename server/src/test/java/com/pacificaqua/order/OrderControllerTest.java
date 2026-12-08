package com.pacificaqua.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.domain.enums.OrderStatus;
import com.pacificaqua.order.OrderDtos.AddressSuggestion;
import com.pacificaqua.order.OrderDtos.CreateOrderRequest;
import com.pacificaqua.order.OrderDtos.DeliverOrderRequest;
import com.pacificaqua.order.OrderDtos.FieldCreateOrderRequest;
import com.pacificaqua.order.OrderDtos.OrderResponse;
import com.pacificaqua.visit.VisitDtos.VisitResponse;
import java.time.LocalDate;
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
class OrderControllerTest {

  @Mock OrderService service;
  @InjectMocks OrderController controller;

  @Test
  void listDelegates() {
    List<OrderResponse> orders = List.of();
    LocalDate day = LocalDate.of(2025, 6, 1);
    when(service.list(
            OrderStatus.PENDING, day, day, day.plusDays(1), 1L, 2L, true, false))
        .thenReturn(orders);
    assertEquals(
        orders,
        controller.list(OrderStatus.PENDING, day, day, day.plusDays(1), 1L, 2L, true, false));
  }

  @Test
  void addressSuggestionsAndMineDelegate() {
    List<AddressSuggestion> suggestions = List.of();
    when(service.addressSuggestions("main", 4L)).thenReturn(suggestions);
    when(service.mine(OrderStatus.PENDING)).thenReturn(List.of());
    assertEquals(suggestions, controller.addressSuggestions("main", 4L));
    assertEquals(List.of(), controller.mine(OrderStatus.PENDING));
  }

  @Test
  void mutateEndpointsDelegate() {
    OrderResponse order = mock(OrderResponse.class);
    VisitResponse visit = mock(VisitResponse.class);
    CreateOrderRequest req = mock(CreateOrderRequest.class);
    FieldCreateOrderRequest fieldReq = mock(FieldCreateOrderRequest.class);
    DeliverOrderRequest deliver = mock(DeliverOrderRequest.class);
    when(service.create(req)).thenReturn(order);
    when(service.createField(fieldReq)).thenReturn(order);
    when(service.update(7L, req)).thenReturn(order);
    when(service.cancel(7L)).thenReturn(order);
    when(service.deliver(7L, deliver)).thenReturn(visit);

    assertEquals(order, controller.create(req));
    assertEquals(order, controller.createField(fieldReq));
    assertEquals(order, controller.update(7L, req));
    assertEquals(order, controller.cancel(7L));
    assertEquals(visit, controller.deliver(7L, deliver));
    verify(service).deliver(7L, deliver);
    verify(service).createField(fieldReq);
  }
}