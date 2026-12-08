package com.pacificaqua.device;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.domain.DevicePushToken;
import com.pacificaqua.domain.enums.OrderPriority;
import com.pacificaqua.domain.enums.OrderStatus;
import com.pacificaqua.order.OrderDtos.OrderResponse;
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

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FcmPushServiceTest {

  @Mock FcmConfig fcmConfig;
  @Mock DevicePushService devices;

  @InjectMocks FcmPushService service;

  @Test
  void sendNewOrderSkipsWhenDisabled() {
    when(fcmConfig.isReady()).thenReturn(false);
    service.sendNewOrder(sampleOrder());
    verify(devices, never()).tokensForUser(2L);
  }

  @Test
  void sendNewOrderSkipsWithoutHelper() {
    OrderResponse o =
        new OrderResponse(
            1L,
            1L,
            "C",
            null,
            null,
            null,
            null,
            BigDecimal.ZERO,
            null,
            null,
            null,
            Instant.now(),
            null,
            null,
            BigDecimal.ZERO,
            null,
            OrderPriority.NORMAL,
            null,
            null,
            OrderStatus.PENDING,
            Instant.now(),
            List.of());
    service.sendNewOrder(o);
    verify(fcmConfig, never()).isReady();
  }

  @Test
  void sendNewOrderSkipsWhenNoTokens() {
    when(fcmConfig.isReady()).thenReturn(true);
    when(devices.tokensForUser(2L)).thenReturn(List.of());
    service.sendNewOrder(sampleOrder());
    verify(devices).tokensForUser(2L);
  }

  @Test
  void sendNewOrderWithTokenWhenNotReadyDoesNotCallFirebase() {
    when(fcmConfig.isReady()).thenReturn(false);
    DevicePushToken t = new DevicePushToken();
    t.setToken("x".repeat(30));
    when(devices.tokensForUser(2L)).thenReturn(List.of(t));
    service.sendNewOrder(sampleOrder());
    verify(devices, never()).tokensForUser(2L);
  }

  private static OrderResponse sampleOrder() {
    return new OrderResponse(
        1L,
        1L,
        "Customer",
        "99",
        "Area",
        null,
        null,
        BigDecimal.ZERO,
        2L,
        "Helper",
        null,
        Instant.now(),
        "Addr",
        null,
        BigDecimal.ZERO,
        null,
        OrderPriority.NORMAL,
        null,
        null,
        OrderStatus.PENDING,
        Instant.now(),
        List.of());
  }
}