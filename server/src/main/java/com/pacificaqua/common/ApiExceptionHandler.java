package com.pacificaqua.common;

import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

  @ExceptionHandler(ApiException.class)
  public ResponseEntity<ApiError> handleApi(ApiException ex) {
    return ResponseEntity.status(ex.getStatus()).body(ApiError.of(ex.getCode(), ex.getMessage()));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
    Map<String, String> details = new HashMap<>();
    String first = null;
    for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
      String msg = humanConstraintMessage(fe);
      details.put(fe.getField(), msg);
      if (first == null) {
        first = humanField(fe.getField()) + ": " + msg;
      }
    }
    String message = first != null ? first : "Validation failed";
    return ResponseEntity.badRequest().body(new ApiError("VALIDATION_ERROR", message, details));
  }

  private static String humanConstraintMessage(FieldError fe) {
    String msg = fe.getDefaultMessage() == null ? "invalid" : fe.getDefaultMessage();
    if ("avatarPath".equals(fe.getField()) || "imagePath".equals(fe.getField())) {
      if (msg.startsWith("size must be between")) {
        return MediaLimits.SIZE_MESSAGE;
      }
    }
    return msg;
  }

  private static String humanField(String field) {
    if (field == null || field.isBlank()) return "Field";
    return switch (field) {
      case "avatarPath" -> "Profile picture";
      case "imagePath" -> "Product image";
      case "defaultRate" -> "Rate";
      case "amountPaid" -> "Amount collected";
      case "amount" -> "Amount";
      case "cityArea" -> "City / area";
      case "phoneOrEmail" -> "Phone or email";
      case "currentPassword" -> "Current password";
      case "newPassword" -> "New password";
      default -> Character.toUpperCase(field.charAt(0)) + field.substring(1);
    };
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ApiError> handleBadJson(HttpMessageNotReadableException ex) {
    return ResponseEntity.badRequest().body(ApiError.of("BAD_REQUEST", "Invalid request body"));
  }

  @ExceptionHandler({AccessDeniedException.class})
  public ResponseEntity<ApiError> handleDenied(AccessDeniedException ex) {
    return ResponseEntity.status(403).body(ApiError.of("FORBIDDEN", "Access denied"));
  }

  @ExceptionHandler({AuthenticationException.class})
  public ResponseEntity<ApiError> handleAuth(AuthenticationException ex) {
    return ResponseEntity.status(401).body(ApiError.of("UNAUTHORIZED", "Login required"));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiError> handleOther(Exception ex) {
    log.error("Unhandled error", ex);
    return ResponseEntity.internalServerError()
        .body(ApiError.of("INTERNAL_ERROR", "Something went wrong"));
  }
}
