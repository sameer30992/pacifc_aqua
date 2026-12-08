package com.pacificaqua.device;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.device.DeviceDtos.RegisterPushTokenRequest;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.support.TestFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DeviceControllerTest {

  @Mock DevicePushService devices;
  @InjectMocks DeviceController controller;

  @AfterEach
  void tearDown() {
    TestFixtures.clearAuth();
  }

  @Test
  void registerPushTokenForFieldUser() {
    TestFixtures.authenticate(UserRole.HELPER);
    RegisterPushTokenRequest body = new RegisterPushTokenRequest("fcm-token-1", "android");
    var res = controller.register(body);
    verify(devices).register(1L, body);
    assertEquals(true, res.get("ok"));
  }

  @Test
  void registerRejectsOfficeOnlyRole() {
    TestFixtures.authenticate(UserRole.ACCOUNTANT);
    RegisterPushTokenRequest body = new RegisterPushTokenRequest("tok", null);
    assertThrows(ApiException.class, () -> controller.register(body));
  }

  @Test
  void unregisterDelegates() {
    TestFixtures.authenticate(TestFixtures.user(42L, UserRole.ADMIN));
    RegisterPushTokenRequest body = new RegisterPushTokenRequest("tok-del", "ios");
    assertEquals(true, controller.unregister(body).get("ok"));
    verify(devices).unregister(42L, "tok-del");
  }
}