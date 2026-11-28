package com.pacificaqua.security;

import com.pacificaqua.common.ApiException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** In-memory sliding-window limiter for auth endpoints (bot / brute-force). */
@Component
public class AuthRateLimiter {
  private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

  public void check(String key, int max, long windowMs) {
    long now = System.currentTimeMillis();
    Deque<Long> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
    synchronized (q) {
      while (!q.isEmpty() && now - q.peekFirst() > windowMs) {
        q.pollFirst();
      }
      if (q.size() >= max) {
        throw ApiException.tooManyRequests("Too many attempts. Try again later.");
      }
      q.addLast(now);
    }
  }

  public void clear(String key) {
    hits.remove(key);
  }

  /** Drop empty / stale buckets occasionally. */
  public void prune(long olderThanMs) {
    long now = System.currentTimeMillis();
    Iterator<Map.Entry<String, Deque<Long>>> it = hits.entrySet().iterator();
    while (it.hasNext()) {
      Map.Entry<String, Deque<Long>> e = it.next();
      Deque<Long> q = e.getValue();
      synchronized (q) {
        while (!q.isEmpty() && now - q.peekFirst() > olderThanMs) q.pollFirst();
        if (q.isEmpty()) it.remove();
      }
    }
  }
}
