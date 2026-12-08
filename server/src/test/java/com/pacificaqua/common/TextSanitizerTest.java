package com.pacificaqua.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class TextSanitizerTest {

  @Test
  void cleanReturnsNullForNull() {
    assertNull(TextSanitizer.clean(null));
  }

  @Test
  void cleanStripsControlCharsAndTrims() {
    assertEquals("hello", TextSanitizer.clean("  hello\u0007  "));
  }

  @Test
  void cleanReturnsNullWhenBlankAfterTrim() {
    assertNull(TextSanitizer.clean("   "));
    assertNull(TextSanitizer.clean("\u0001\u0002"));
  }

  @Test
  void cleanRejectsScriptPayload() {
    ApiException ex = assertThrows(ApiException.class, () -> TextSanitizer.clean("<script>alert(1)</script>"));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    assertEquals("Invalid characters in text", ex.getMessage());
  }

  @Test
  void cleanRejectsJavascriptUri() {
    assertThrows(ApiException.class, () -> TextSanitizer.clean("javascript:alert(1)"));
  }

  @Test
  void cleanRejectsOnclickHandler() {
    assertThrows(ApiException.class, () -> TextSanitizer.clean("<div onclick=evil>"));
  }

  @Test
  void cleanAllowsSafeText() {
    assertEquals("Pacific Aqua", TextSanitizer.clean("Pacific Aqua"));
  }

  @Test
  void cleanRequiredThrowsWhenMissing() {
    ApiException ex = assertThrows(ApiException.class, () -> TextSanitizer.cleanRequired("  ", "Name"));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    assertEquals("Name is required", ex.getMessage());
  }

  @Test
  void cleanRequiredReturnsCleanedValue() {
    assertEquals("Jane", TextSanitizer.cleanRequired("  Jane  ", "Name"));
  }
}