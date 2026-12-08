package com.pacificaqua.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ApiErrorTest {

  @Test
  void ofFactoryAndRecordAccessors() {
    ApiError err = ApiError.of("UNAUTHORIZED", "Login required");
    assertEquals("UNAUTHORIZED", err.code());
    assertEquals("Login required", err.message());
    assertNull(err.details());

    ApiError detailed = new ApiError("BAD_REQUEST", "Invalid", Map.of("field", "name"));
    assertEquals("name", detailed.details().get("field"));
  }
}