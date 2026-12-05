package com.pacificaqua.product;

import com.pacificaqua.common.MediaLimits;
import com.pacificaqua.domain.enums.EntityStatus;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public final class ProductDtos {
  private ProductDtos() {}

  public record ProductResponse(
      Long id,
      String code,
      String name,
      String category,
      String unit,
      BigDecimal defaultRate,
      /** Units (bottles/pouches) per box; null when sold as a single unit. */
      Integer caseQty,
      /** defaultRate / caseQty when caseQty &gt; 1; otherwise null. */
      BigDecimal unitRate,
      /** Buy price per box / unit. */
      BigDecimal costRate,
      Integer stock,
      EntityStatus status,
      String imagePath) {}

  public record ProductRequest(
      @Size(max = 40) String code,
      @NotBlank @Size(max = 120) String name,
      /** Optional · derived from unit when blank. */
      @Size(max = 60) String category,
      @NotBlank @Size(max = 40) String unit,
      @NotNull BigDecimal defaultRate,
      Integer caseQty,
      BigDecimal costRate,
      Integer stock,
      EntityStatus status,
      /** data URL, existing path, or null */
      @Size(max = MediaLimits.MAX_DATA_URL_CHARS, message = MediaLimits.SIZE_MESSAGE)
          String imagePath) {}

  public record StockPatch(
      @NotNull Integer stock,
      /** When increasing stock, optional override of amount paid (else qty × costRate). */
      @Digits(integer = 10, fraction = 2, message = "is too large (max ₹9,99,99,99,999.99)")
          BigDecimal amountPaid) {}

  public record PurchaseResponse(
      Long id,
      Long productId,
      String productName,
      String productUnit,
      Integer caseQty,
      Integer qty,
      BigDecimal unitCost,
      BigDecimal amountPaid,
      Instant purchasedAt,
      String note) {}

  public record PsSummaryResponse(
      int purchasedQty,
      BigDecimal amountPaid,
      int soldQty,
      BigDecimal income,
      BigDecimal cogs,
      BigDecimal margin) {}
}
