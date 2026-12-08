package com.pacificaqua.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pacificaqua.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AuthRateLimiterTest {

  @Test
  void checkEnforcesWindow() {
    AuthRateLimiter limiter = new AuthRateLimiter();
    String key = "login:1.2.3.4";
    for (int i = 0; i < 3; i++) {
      limiter.check(key, 3, 60_000L);
    }
    ApiException ex = assertThrows(ApiException.class, () -> limiter.check(key, 3, 60_000L));
    assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
  }

  @Test
  void clearResetsKey() {
    AuthRateLimiter limiter = new AuthRateLimiter();
    String key = "refresh:ip";
    limiter.check(key, 1, 60_000L);
    limiter.clear(key);
    assertDoesNotThrow(() -> limiter.check(key, 1, 60_000L));
  }

  @Test
  void pruneDropsStaleBuckets() throws InterruptedException {
    AuthRateLimiter limiter = new AuthRateLimiter();
    limiter.check("old", 5, 10L);
    Thread.sleep(20);
    limiter.prune(15L);
    assertDoesNotThrow(() -> limiter.check("old", 5, 60_000L));
  }
}