package com.pacificaqua.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ApiExceptionTest {

  @Test
  void constructorAndGetters() {
    ApiException ex = new ApiException(HttpStatus.CONFLICT, "CONFLICT", "dup");
    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    assertEquals("CONFLICT", ex.getCode());
    assertEquals("dup", ex.getMessage());
  }

  @Test
  void factories() {
    assertEquals(HttpStatus.BAD_REQUEST, ApiException.badRequest("b").getStatus());
    assertEquals(HttpStatus.UNAUTHORIZED, ApiException.unauthorized("u").getStatus());
    assertEquals(HttpStatus.FORBIDDEN, ApiException.forbidden("f").getStatus());
    assertEquals(HttpStatus.NOT_FOUND, ApiException.notFound("n").getStatus());
    assertEquals(HttpStatus.CONFLICT, ApiException.conflict("c").getStatus());
    assertEquals(HttpStatus.TOO_MANY_REQUESTS, ApiException.tooManyRequests("r").getStatus());
  }
}