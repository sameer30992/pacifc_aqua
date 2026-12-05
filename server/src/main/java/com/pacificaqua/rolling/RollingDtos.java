package com.pacificaqua.rolling;

import com.pacificaqua.domain.enums.RollingSessionStatus;
import com.pacificaqua.domain.enums.RollingType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class RollingDtos {
  private RollingDtos() {}

  public record DailyLineRequest(@NotNull Long productId, @NotNull Integer qty) {}

  public record StopRequest(@NotNull Long customerId, Integer sortOrder) {}

  public record CrewRequest(@NotNull Long driverUserId, Long helperUserId) {}

  public record UpsertRollingRequest(
      @NotBlank @Size(max = 120) String name,
      @NotNull RollingType type,
      Boolean repeatDaily,
      LocalDate forDate,
      Boolean active,
      @Valid CrewRequest crew,
      @Valid List<StopRequest> stops) {}

  public record ReorderStopsRequest(@NotEmpty List<Long> stopIdsInOrder) {}

  public record SessionLineRequest(
      @NotNull Long productId,
      @NotNull Integer qtyLifted,
      Integer qtyDelivered,
      Integer qtyReturnedFull,
      Integer qtyEmpties,
      @Size(max = 500) String varianceNote) {}

  public record LoadSessionRequest(
      LocalDate sessionDate,
      @Size(max = 500) String notes,
      @NotEmpty @Valid List<SessionLineRequest> lines) {}

  public record CloseSessionRequest(
      @Size(max = 500) String notes, @NotEmpty @Valid List<SessionLineRequest> lines) {}

  public record DailyLineResponse(Long productId, String productName, int qty) {}

  public record StopResponse(
      Long id,
      Long customerId,
      String customerName,
      String customerPhone,
      String customerAvatarPath,
      String customerArea,
      String customerCardNo,
      int sortOrder,
      List<DailyLineResponse> standingDaily,
      List<DailyLineResponse> mergedForDate,
      boolean visitedToday) {}

  public record CrewResponse(
      Long driverUserId,
      String driverName,
      Long helperUserId,
      String helperName) {}

  public record SessionLineResponse(
      Long productId,
      String productName,
      int qtyLifted,
      int qtyDelivered,
      int qtyReturnedFull,
      int qtyEmpties,
      String varianceNote) {}

  public record SessionResponse(
      Long id,
      Long rollingId,
      LocalDate sessionDate,
      RollingSessionStatus status,
      Instant startedAt,
      Instant closedAt,
      String notes,
      Long loadLockUserId,
      String loadLockUserName,
      Instant loadLockHeldAt,
      List<SessionLineResponse> lines) {}

  public record RollingSummaryResponse(
      Long id,
      String name,
      RollingType type,
      boolean repeatDaily,
      LocalDate forDate,
      boolean active,
      CrewResponse crew,
      int stopCount,
      Integer doneToday,
      Integer pendingToday,
      String sessionStatus) {}

  public record RollingDetailResponse(
      Long id,
      String name,
      RollingType type,
      boolean repeatDaily,
      LocalDate forDate,
      boolean active,
      CrewResponse crew,
      List<StopResponse> stops,
      SessionResponse todaySession) {}

  public record NextStopResponse(
      Long rollingId,
      String rollingName,
      Long stopId,
      int sortOrder,
      int remainingStops,
      int totalStops,
      Long customerId,
      String customerName,
      String customerPhone,
      List<DailyLineResponse> products,
      SessionResponse openSession) {}

  public record SetDailyLinesRequest(@Valid List<DailyLineRequest> lines) {}
}
