package com.pacificaqua.product;

import com.pacificaqua.domain.enums.EntityStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public final class ProductDtos {
  private ProductDtos() {}

  public record ProductResponse(
      Long id,
      String code,
      String name,
      String category,
      String unit,
      BigDecimal defaultRate,
      Integer stock,
      EntityStatus status,
      String imagePath) {}

  public record ProductRequest(
      @Size(max = 40) String code,
      @NotBlank @Size(max = 120) String name,
      @NotBlank @Size(max = 60) String category,
      @NotBlank @Size(max = 40) String unit,
      @NotNull BigDecimal defaultRate,
      Integer stock,
      EntityStatus status,
      /** data URL, existing path, or null */
      @Size(max = 2_500_000) String imagePath) {}

  public record StockPatch(@NotNull Integer stock) {}
}
