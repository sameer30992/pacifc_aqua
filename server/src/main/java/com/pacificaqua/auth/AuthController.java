package com.pacificaqua.auth;

import com.pacificaqua.auth.AuthDtos.LoginRequest;
import com.pacificaqua.auth.AuthDtos.ProfileUpdateRequest;
import com.pacificaqua.auth.AuthDtos.RefreshRequest;
import com.pacificaqua.auth.AuthDtos.SessionResponse;
import com.pacificaqua.auth.AuthDtos.SignupRequest;
import com.pacificaqua.auth.AuthDtos.UserDto;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.security.ClientIp;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {
  private final AuthService authService;
  private final UserRepository users;
  private final AuthCookieService cookies;

  public AuthController(AuthService authService, UserRepository users, AuthCookieService cookies) {
    this.authService = authService;
    this.users = users;
    this.cookies = cookies;
  }

  @PostMapping("/login")
  public SessionResponse login(
      @Valid @RequestBody LoginRequest request,
      HttpServletRequest httpRequest,
      HttpServletResponse response) {
    var auth = authService.login(request, ClientIp.from(httpRequest));
    cookies.writeTokens(response, auth.accessToken(), auth.refreshToken());
    return toSession(auth, Boolean.TRUE.equals(request.returnTokens()));
  }

  /** Public signup is disabled — create staff via /employees (admin only). */
  @PostMapping("/signup")
  public SessionResponse signup(@Valid @RequestBody SignupRequest request) {
    throw ApiException.forbidden("Public signup is disabled. Ask an admin to create your account.");
  }

  @PostMapping("/refresh")
  public SessionResponse refresh(
      @RequestBody(required = false) RefreshRequest body,
      HttpServletRequest request,
      HttpServletResponse response) {
    String refresh = cookies.read(request, AuthCookieService.REFRESH_COOKIE);
    boolean returnTokens = false;
    if ((refresh == null || refresh.isBlank()) && body != null && body.refreshToken() != null) {
      refresh = body.refreshToken();
      returnTokens = true;
    }
    if (refresh == null || refresh.isBlank()) {
      throw ApiException.unauthorized("Missing refresh session");
    }
    var auth = authService.refresh(refresh);
    cookies.writeTokens(response, auth.accessToken(), auth.refreshToken());
    return toSession(auth, returnTokens);
  }

  @PostMapping("/logout")
  public Map<String, String> logout(HttpServletResponse response) {
    cookies.clear(response);
    return Map.of("status", "ok");
  }

  private static SessionResponse toSession(AuthDtos.AuthResponse auth, boolean returnTokens) {
    if (returnTokens) {
      return SessionResponse.withTokens(auth.user(), auth.accessToken(), auth.refreshToken());
    }
    return SessionResponse.cookiesOnly(auth.user());
  }

  @GetMapping("/me")
  public UserDto me() {
    UserPrincipal principal = SecurityUtils.requireUser();
    return users.findById(principal.getId())
        .map(AuthService::toDto)
        .orElseThrow();
  }

  @PutMapping("/profile")
  public UserDto updateProfile(@Valid @RequestBody ProfileUpdateRequest request) {
    UserPrincipal principal = SecurityUtils.requireUser();
    return authService.updateProfile(principal.getId(), request);
  }
}
