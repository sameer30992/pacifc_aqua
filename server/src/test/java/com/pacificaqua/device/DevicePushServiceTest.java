package com.pacificaqua.device;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.device.DeviceDtos.RegisterPushTokenRequest;
import com.pacificaqua.domain.DevicePushToken;
import com.pacificaqua.repo.DevicePushTokenRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DevicePushServiceTest {

  @Mock DevicePushTokenRepository tokens;

  @InjectMocks DevicePushService service;

  @Test
  void registerRejectsShortToken() {
    assertThrows(
        ApiException.class,
        () -> service.register(1L, new RegisterPushTokenRequest("short", "android")));
  }

  @Test
  void registerRejectsTokenOwnedByOtherUser() {
    DevicePushToken existing = new DevicePushToken();
    existing.setUserId(2L);
    existing.setToken("x".repeat(30));
    when(tokens.findByToken(existing.getToken())).thenReturn(Optional.of(existing));
    assertThrows(
        ApiException.class,
        () -> service.register(1L, new RegisterPushTokenRequest(existing.getToken(), null)));
  }

  @Test
  void registerCreatesNewToken() {
    String token = "a".repeat(30);
    when(tokens.findByToken(token)).thenReturn(Optional.empty());
    ArgumentCaptor<DevicePushToken> cap = ArgumentCaptor.forClass(DevicePushToken.class);
    service.register(5L, new RegisterPushTokenRequest("  " + token + "  ", "ANDROID"));
    verify(tokens).save(cap.capture());
    assertEquals(5L, cap.getValue().getUserId());
    assertEquals("android", cap.getValue().getPlatform());
  }

  @Test
  void unregisterAndList() {
    service.unregister(1L, "  tok  ");
    verify(tokens).deleteByUserIdAndToken(1L, "tok");
    when(tokens.findByUserId(1L)).thenReturn(List.of());
    assertEquals(0, service.tokensForUser(1L).size());
    service.removeToken(null);
    service.removeToken(" ");
  }
}