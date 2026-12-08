package com.pacificaqua.security;

import com.pacificaqua.common.ApiException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Temporary lock after repeated failed logins (per phone/email + IP). */
@Component
public class LoginLockoutService {
  private static final int MAX_FAILURES = 8;
  private static final long LOCK_MS = 15 * 60 * 1000L;

  private record State(int failures, long lockedUntil) {}

  private final Map<String, State> states = new ConcurrentHashMap<>();

  public void assertNotLocked(String key) {
    State s = states.get(key);
    if (s == null) return;
    if (s.lockedUntil > System.currentTimeMillis()) {
      throw ApiException.tooManyRequests("Account temporarily locked. Try again in 15 minutes.");
    }
  }

  public void onFailure(String key) {
    states.compute(key, (k, prev) -> {
      long now = System.currentTimeMillis();
      // lockedUntil==0 means "not locked"; only reset the counter after an expired lock window
      boolean lockExpired = prev != null && prev.lockedUntil > 0 && prev.lockedUntil < now;
      int fails = (prev == null || lockExpired) ? 1 : prev.failures + 1;
      long until = fails >= MAX_FAILURES ? now + LOCK_MS : 0L;
      return new State(fails >= MAX_FAILURES ? 0 : fails, until);
    });
  }

  public void onSuccess(String key) {
    states.remove(key);
  }
}
