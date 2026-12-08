package com.pacificaqua.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

class ApiExceptionHandlerTest {

  private final ApiExceptionHandler handler = new ApiExceptionHandler();

  @Test
  void handleApi() {
    ResponseEntity<ApiError> res =
        handler.handleApi(ApiException.forbidden("Nope"));
    assertEquals(HttpStatus.FORBIDDEN, res.getStatusCode());
    assertEquals("FORBIDDEN", res.getBody().code());
    assertEquals("Nope", res.getBody().message());
  }

  @Test
  void handleValidation() {
    MethodArgumentNotValidException ex = mock(MethodArgumentNotValidException.class);
    BindingResult binding = mock(BindingResult.class);
    when(ex.getBindingResult()).thenReturn(binding);
    FieldError fe = new FieldError("req", "avatarPath", "size must be between 0 and 280000");
    when(binding.getFieldErrors()).thenReturn(List.of(fe));

    ResponseEntity<ApiError> res = handler.handleValidation(ex);
    assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
    assertEquals("VALIDATION_ERROR", res.getBody().code());
    assertEquals("Profile picture: " + MediaLimits.SIZE_MESSAGE, res.getBody().message());
    assertEquals(MediaLimits.SIZE_MESSAGE, res.getBody().details().get("avatarPath"));
  }

  @Test
  void handleValidationWithHumanFields() {
    MethodArgumentNotValidException ex = mock(MethodArgumentNotValidException.class);
    BindingResult binding = mock(BindingResult.class);
    when(ex.getBindingResult()).thenReturn(binding);
    FieldError fe = new FieldError("req", "amountPaid", null, false, null, null, null);
    when(binding.getFieldErrors()).thenReturn(List.of(fe));

    ResponseEntity<ApiError> res = handler.handleValidation(ex);
    assertEquals("Amount collected: invalid", res.getBody().message());
  }

  @Test
  void handleValidationEmptyErrors() {
    MethodArgumentNotValidException ex = mock(MethodArgumentNotValidException.class);
    BindingResult binding = mock(BindingResult.class);
    when(ex.getBindingResult()).thenReturn(binding);
    when(binding.getFieldErrors()).thenReturn(List.of());

    ResponseEntity<ApiError> res = handler.handleValidation(ex);
    assertEquals("Validation failed", res.getBody().message());
  }

  @Test
  void handleBadJson() {
    ResponseEntity<ApiError> res =
        handler.handleBadJson(mock(HttpMessageNotReadableException.class));
    assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
    assertEquals("Invalid request body", res.getBody().message());
  }

  @Test
  void handleDenied() {
    ResponseEntity<ApiError> res = handler.handleDenied(new AccessDeniedException("x"));
    assertEquals(403, res.getStatusCode().value());
    assertEquals("Access denied", res.getBody().message());
  }

  @Test
  void handleAuth() {
    ResponseEntity<ApiError> res = handler.handleAuth(new BadCredentialsException("bad"));
    assertEquals(401, res.getStatusCode().value());
    assertEquals("Login required", res.getBody().message());
  }

  @Test
  void handleOther() {
    ResponseEntity<ApiError> res = handler.handleOther(new RuntimeException("boom"));
    assertEquals(500, res.getStatusCode().value());
    assertEquals("INTERNAL_ERROR", res.getBody().code());
    assertNotNull(res.getBody().message());
  }

  @Test
  void handleValidationMapsKnownFieldLabels() {
    MethodArgumentNotValidException ex = mock(MethodArgumentNotValidException.class);
    BindingResult binding = mock(BindingResult.class);
    when(ex.getBindingResult()).thenReturn(binding);
    when(binding.getFieldErrors())
        .thenReturn(
            List.of(
                new FieldError("req", "imagePath", "size must be between 0 and 1"),
                new FieldError("req", "phoneOrEmail", "must not be blank"),
                new FieldError("req", "defaultRate", "must be positive"),
                new FieldError("req", "cityArea", "too long"),
                new FieldError("req", "currentPassword", "required"),
                new FieldError("req", "newPassword", "too short"),
                new FieldError("req", "amount", "bad"),
                new FieldError("req", "unknownField", "x")));

    ResponseEntity<ApiError> res = handler.handleValidation(ex);
    assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
    assertEquals(MediaLimits.SIZE_MESSAGE, res.getBody().details().get("imagePath"));
    assertEquals("must not be blank", res.getBody().details().get("phoneOrEmail"));
  }
}