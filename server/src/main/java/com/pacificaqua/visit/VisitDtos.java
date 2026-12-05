package com.pacificaqua.visit;

import com.pacificaqua.domain.enums.PaymentMode;
import com.pacificaqua.domain.enums.PaymentStatus;
import com.pacificaqua.domain.enums.VisitStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class VisitDtos {
  private VisitDtos() {}

  public record LineRequest(
      @NotNull Long productId,
      @NotNull Integer qtyDiya,
      @NotNull Integer qtyMila) {}

  public record CreateVisitRequest(
      @NotNull Long customerId,
      Long helperId,
      Instant visitAt,
      /** Empty allowed for payment-only collection against previous dues. */
      @NotNull @Valid List<LineRequest> lines,
      @NotNull
          @Digits(
              integer = 10,
              fraction = 2,
              message = "is too large (max ₹9,99,99,99,999.99)")
          BigDecimal amountPaid,
      @NotNull PaymentMode paymentMode,
      @Size(max = 500) String remarks,
      @Size(max = 64) String clientRequestId) {}

  public record PaymentRequest(
      @NotNull
          @Digits(
              integer = 10,
              fraction = 2,
              message = "is too large (max ₹9,99,99,99,999.99)")
          BigDecimal amount,
      @NotNull PaymentMode mode) {}

  public record VoidRequest(
      @NotNull @Size(max = 500) String reason,
      /** When true, add Given qty back to factory product stock. */
      Boolean restoreStock) {}

  public record UpdateVisitRequest(
      Long helperId,
      Instant visitAt,
      @NotNull @Valid List<LineRequest> lines,
      @NotNull
          @Digits(
              integer = 10,
              fraction = 2,
              message = "is too large (max ₹9,99,99,99,999.99)")
          BigDecimal amountPaid,
      @NotNull PaymentMode paymentMode,
      @Size(max = 500) String remarks) {}

  public record LineResponse(
      Long productId,
      String productName,
      BigDecimal rate,
      Integer qtyDiya,
      Integer qtyMila,
      BigDecimal lineAmount) {}

  public record VisitResponse(
      Long id,
      String visitNo,
      Long customerId,
      String customerName,
      String customerPhone,
      String customerArea,
      String customerCardNo,
      String customerAvatarPath,
      Long helperId,
      String helperName,
      String helperAvatarPath,
      Long tripId,
      Instant visitAt,
      PaymentMode paymentMode,
      PaymentStatus paymentStatus,
      BigDecimal amountTotal,
      BigDecimal amountPaid,
      BigDecimal balance,
      String remarks,
      VisitStatus status,
      List<LineResponse> lines) {}

  public record VisitAuditResponse(
      Long id,
      Long visitId,
      String action,
      Long actorId,
      String actorName,
      String summary,
      String beforeJson,
      String afterJson,
      Instant createdAt) {}
}
