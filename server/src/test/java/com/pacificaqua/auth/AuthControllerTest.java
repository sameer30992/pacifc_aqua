package com.pacificaqua.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.auth.AuthDtos.AuthResponse;
import com.pacificaqua.auth.AuthDtos.LoginRequest;
import com.pacificaqua.auth.AuthDtos.ProfileUpdateRequest;
import com.pacificaqua.auth.AuthDtos.RefreshRequest;
import com.pacificaqua.auth.AuthDtos.SessionResponse;
import com.pacificaqua.auth.AuthDtos.SignupRequest;
import com.pacificaqua.auth.AuthDtos.UserDto;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.support.TestFixtures;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthControllerTest {

  @Mock AuthService authService;
  @Mock UserRepository users;
  @Mock AuthCookieService cookies;
  @InjectMocks AuthController controller;

  @AfterEach
  void tearDown() {
    TestFixtures.clearAuth();
  }

  @Test
  void loginWritesCookiesAndReturnsCookiesOnlySession() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    HttpServletResponse response = mock(HttpServletResponse.class);
  UserDto user = new UserDto(1L, "Sameer", "9999999999", null, UserRole.SUPERADMIN, null);
    AuthResponse auth = new AuthResponse("access-jwt", "refresh-jwt", user);
    when(authService.login(any(LoginRequest.class), any())).thenReturn(auth);

    SessionResponse session =
        controller.login(new LoginRequest("9999999999", "admin123", null, false), request, response);

    verify(cookies).writeTokens(response, "access-jwt", "refresh-jwt");
    assertEquals(user, session.user());
    assertNull(session.accessToken());
    assertNull(session.refreshToken());
  }

  @Test
  void loginReturnTokensIncludesBodyTokens() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    HttpServletResponse response = mock(HttpServletResponse.class);
    UserDto user = new UserDto(1L, "Sameer", "9999999999", null, UserRole.SUPERADMIN, null);
    when(authService.login(any(), any()))
        .thenReturn(new AuthResponse("a", "r", user));

    SessionResponse session =
        controller.login(new LoginRequest("x", "y", null, true), request, response);

    assertEquals("a", session.accessToken());
    assertEquals("r", session.refreshToken());
  }

  @Test
  void signupIsDisabled() {
    assertThrows(
        ApiException.class,
        () ->
            controller.signup(
                new SignupRequest("New User", "9000000099", "password12")));
  }

  @Test
  void refreshFromCookie() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    HttpServletResponse response = mock(HttpServletResponse.class);
    UserDto user = new UserDto(2L, "Helper", "9000000001", null, UserRole.HELPER, null);
    when(cookies.read(request, AuthCookieService.REFRESH_COOKIE)).thenReturn("refresh-cookie");
    when(authService.refresh("refresh-cookie"))
        .thenReturn(new AuthResponse("new-a", "new-r", user));

    SessionResponse session = controller.refresh(null, request, response);

    verify(cookies).writeTokens(response, "new-a", "new-r");
    assertNull(session.accessToken());
  }

  @Test
  void refreshFromBodyWhenCookieMissing() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    HttpServletResponse response = mock(HttpServletResponse.class);
    UserDto user = new UserDto(2L, "Helper", "9000000001", null, UserRole.HELPER, null);
    when(cookies.read(request, AuthCookieService.REFRESH_COOKIE)).thenReturn(null);
    when(authService.refresh("body-refresh"))
        .thenReturn(new AuthResponse("a", "r", user));

    SessionResponse session =
        controller.refresh(new RefreshRequest("body-refresh"), request, response);

    assertEquals("a", session.accessToken());
    assertEquals("r", session.refreshToken());
  }

  @Test
  void refreshMissingSessionThrows() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    HttpServletResponse response = mock(HttpServletResponse.class);
    when(cookies.read(request, AuthCookieService.REFRESH_COOKIE)).thenReturn(null);

    assertThrows(ApiException.class, () -> controller.refresh(null, request, response));
  }

  @Test
  void logoutClearsCookies() {
    HttpServletResponse response = mock(HttpServletResponse.class);
    assertEquals("ok", controller.logout(response).get("status"));
    verify(cookies).clear(response);
  }

  @Test
  void meReturnsCurrentUser() {
    var user = TestFixtures.user(5L, UserRole.ADMIN);
    TestFixtures.authenticate(user);
    when(users.findById(5L)).thenReturn(Optional.of(user));

    UserDto dto = controller.me();

    assertEquals(5L, dto.id());
    assertEquals(UserRole.ADMIN, dto.role());
  }

  @Test
  void updateProfileDelegates() {
    var user = TestFixtures.user(3L, UserRole.ACCOUNTANT);
    TestFixtures.authenticate(user);
    ProfileUpdateRequest req = new ProfileUpdateRequest("New Name", null, null, null, null);
    UserDto updated = new UserDto(3L, "New Name", user.getPhone(), null, UserRole.ACCOUNTANT, null);
    when(authService.updateProfile(3L, req)).thenReturn(updated);

    assertEquals(updated, controller.updateProfile(req));
    verify(authService).updateProfile(3L, req);
  }
}