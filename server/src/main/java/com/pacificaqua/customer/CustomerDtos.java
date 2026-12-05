package com.pacificaqua.customer;

import com.pacificaqua.common.MediaLimits;
import com.pacificaqua.domain.enums.CustomerType;
import com.pacificaqua.domain.enums.EntityStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public final class CustomerDtos {
  private CustomerDtos() {}

  public record CustomerSyncMeta(
      Instant customersRevision,
      Instant balancesRevision,
      long activeCount) {}

  public record CustomerResponse(
      Long id,
      String name,
      String phone,
      String cityArea,
      CustomerType type,
      String cardNo,
      String notes,
      Long routeHelperId,
      String avatarPath,
      EntityStatus status,
      BigDecimal outstanding,
      Instant createdAt) {}

  public record CustomerRequest(
      @NotBlank @Size(max = 160) String name,
      @Size(max = 20) String phone,
      @Size(max = 120) String cityArea,
      @NotNull CustomerType type,
      @Size(max = 40) String cardNo,
      @Size(max = 500) String notes,
      Long routeHelperId,
      /** data URL, existing path, or null — persisted to disk before DB store */
      @Size(max = MediaLimits.MAX_DATA_URL_CHARS, message = MediaLimits.SIZE_MESSAGE)
          String avatarPath) {}
}
