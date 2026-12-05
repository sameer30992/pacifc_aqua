package com.pacificaqua.order;

import com.pacificaqua.domain.enums.OrderPriority;
import com.pacificaqua.domain.enums.OrderStatus;
import com.pacificaqua.domain.enums.PaymentMode;
import com.pacificaqua.visit.VisitDtos.LineRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderDtos {
  private OrderDtos() {}

  public record OrderLineRequest(@NotNull Long productId, @NotNull Integer qty) {}

  public record CreateOrderRequest(
      @NotNull Long customerId,
      Long helperId,
      @NotNull Instant scheduledAt,
      @Size(max = 500) String deliveryAddress,
      @Size(max = 1000) String mapLink,
      @Size(max = 500) String notes,
      @Digits(
              integer = 10,
              fraction = 2,
              message = "is too large (max ₹9,99,99,99,999.99)")
          BigDecimal advancePaid,
      PaymentMode advancePaymentMode,
      @Valid List<OrderLineRequest> lines) {}

  public record DeliverOrderRequest(
      @NotEmpty @Valid List<LineRequest> lines,
      @NotNull
          @Digits(
              integer = 10,
              fraction = 2,
              message = "is too large (max ₹9,99,99,99,999.99)")
          BigDecimal amountPaid,
      @NotNull PaymentMode paymentMode,
      @Size(max = 500) String remarks,
      Instant visitAt) {}

  public record OrderLineResponse(Long productId, String productName, Integer qty) {}

  public record OrderResponse(
      Long id,
      Long customerId,
      String customerName,
      String customerPhone,
      String customerArea,
      String customerCardNo,
      String customerAvatarPath,
      BigDecimal customerDue,
      Long helperId,
      String helperName,
      String helperAvatarPath,
      Instant scheduledAt,
      String deliveryAddress,
      String mapLink,
      BigDecimal advancePaid,
      PaymentMode advancePaymentMode,
      /** Deprecated — kept for older clients; always NORMAL. */
      OrderPriority priority,
      /** Deprecated — unused. */
      Integer expectedHours,
      String notes,
      OrderStatus status,
      Instant createdAt,
      List<OrderLineResponse> lines) {}

  public record OrderCreatedEvent(
      String type,
      Long orderId,
      Long customerId,
      String customerName,
      Instant scheduledAt,
      String deliveryAddress,
      String mapLink,
      Instant createdAt) {}

  public record AddressSuggestion(String address, String mapLink) {}
}
