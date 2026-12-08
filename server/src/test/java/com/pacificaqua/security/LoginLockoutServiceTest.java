package com.pacificaqua.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pacificaqua.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class LoginLockoutServiceTest {

  @Test
  void locksAfterMaxFailures() {
    LoginLockoutService lockout = new LoginLockoutService();
    String key = "user|ip";
    for (int i = 0; i < 7; i++) {
      lockout.onFailure(key);
      assertDoesNotThrow(() -> lockout.assertNotLocked(key));
    }
    lockout.onFailure(key);
    ApiException ex = assertThrows(ApiException.class, () -> lockout.assertNotLocked(key));
    assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
  }

  @Test
  void successClearsState() {
    LoginLockoutService lockout = new LoginLockoutService();
    String key = "u|ip";
    lockout.onFailure(key);
    lockout.onSuccess(key);
    assertDoesNotThrow(() -> lockout.assertNotLocked(key));
  }
}