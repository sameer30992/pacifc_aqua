package com.pacificaqua.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.auth.AuthDtos.LoginRequest;
import com.pacificaqua.auth.AuthDtos.ProfileUpdateRequest;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.common.AvatarStorageService;
import com.pacificaqua.domain.User;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.security.LoginLockoutService;
import com.pacificaqua.support.TestFixtures;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

  @Mock UserRepository users;
  @Mock PasswordEncoder encoder;
  @Mock LoginLockoutService lockout;
  @Mock AvatarStorageService avatars;
  JwtService jwtService;
  AuthService auth;

  @BeforeEach
  void setUp() {
    jwtService = new JwtService(TestFixtures.appProperties());
    auth = new AuthService(users, encoder, jwtService, lockout, avatars);
  }

  @Test
  void loginSuccessAdmin() {
    User user = TestFixtures.user(1L, UserRole.ADMIN);
    when(users.findByPhone("9999999999")).thenReturn(Optional.of(user));
    when(encoder.matches("admin123", user.getPasswordHash())).thenReturn(true);

    var resp = auth.login(new LoginRequest("9999999999", "admin123", "ADMIN", false), "127.0.0.1");
    assertNotNull(resp.accessToken());
    assertEquals(UserRole.ADMIN, resp.user().role());
    verify(lockout).onSuccess(anyString());
  }

  @Test
  void loginRejectsHelperOnAdmin() {
    User user = TestFixtures.user(2L, UserRole.HELPER);
    when(users.findByPhone("9000000001")).thenReturn(Optional.of(user));
    when(encoder.matches(anyString(), anyString())).thenReturn(true);
    assertThrows(
        ApiException.class,
        () -> auth.login(new LoginRequest("9000000001", "helper123", "ADMIN", false), "1.1.1.1"));
  }

  @Test
  void loginRejectsAccountantOnField() {
    User user = TestFixtures.user(3L, UserRole.ACCOUNTANT);
    when(users.findByPhone("9000000002")).thenReturn(Optional.of(user));
    when(encoder.matches(anyString(), anyString())).thenReturn(true);
    assertThrows(
        ApiException.class,
        () -> auth.login(new LoginRequest("9000000002", "x", "FIELD", false), "1.1.1.1"));
  }

  @Test
  void loginInvalidCredentialsLocks() {
    when(users.findByPhone("x")).thenReturn(Optional.empty());
    when(users.findByEmailIgnoreCase("x")).thenReturn(Optional.empty());
    assertThrows(
        ApiException.class,
        () -> auth.login(new LoginRequest("x", "bad", "ADMIN", false), "ip"));
    verify(lockout).onFailure(anyString());
    verify(lockout, never()).onSuccess(anyString());
  }

  @Test
  void loginInvalidAppMode() {
    User user = TestFixtures.user(1L, UserRole.ADMIN);
    when(users.findByPhone("9999999999")).thenReturn(Optional.of(user));
    when(encoder.matches(anyString(), anyString())).thenReturn(true);
    assertThrows(
        ApiException.class,
        () -> auth.login(new LoginRequest("9999999999", "p", "OTHER", false), "ip"));
  }

  @Test
  void refreshIssuesNewTokens() {
    User user = TestFixtures.user(5L, UserRole.ADMIN);
    String refresh = jwtService.createRefreshToken(user);
    when(users.findById(5L)).thenReturn(Optional.of(user));
    var resp = auth.refresh(refresh);
    assertNotNull(resp.accessToken());
  }

  @Test
  void refreshRejectsAccessToken() {
    User user = TestFixtures.user(5L, UserRole.ADMIN);
    String access = jwtService.createAccessToken(user);
    assertThrows(ApiException.class, () -> auth.refresh(access));
  }

  @Test
  void refreshRejectsInactive() {
    User user = TestFixtures.user(5L, UserRole.ADMIN);
    user.setStatus(UserStatus.INACTIVE);
    String refresh = jwtService.createRefreshToken(user);
    when(users.findById(5L)).thenReturn(Optional.of(user));
    assertThrows(ApiException.class, () -> auth.refresh(refresh));
  }

  @Test
  void updateProfileNameOnly() {
    User user = TestFixtures.user(1L, UserRole.ADMIN);
    when(users.findById(1L)).thenReturn(Optional.of(user));
    when(users.save(any())).thenAnswer(inv -> inv.getArgument(0));
    var dto =
        auth.updateProfile(1L, new ProfileUpdateRequest("New Name", null, null, null, null));
    assertEquals("New Name", dto.name());
  }

  @Test
  void updateProfileRequiresCurrentPasswordForPhone() {
    User user = TestFixtures.user(1L, UserRole.ADMIN);
    when(users.findById(1L)).thenReturn(Optional.of(user));
    assertThrows(
        ApiException.class,
        () ->
            auth.updateProfile(
                1L, new ProfileUpdateRequest(null, null, "9111111111", null, null)));
  }

  @Test
  void updateProfileNothingToUpdate() {
    User user = TestFixtures.user(1L, UserRole.ADMIN);
    when(users.findById(1L)).thenReturn(Optional.of(user));
    assertThrows(
        ApiException.class,
        () -> auth.updateProfile(1L, new ProfileUpdateRequest(null, null, null, null, null)));
  }

  @Test
  void loginFieldSuccessForHelper() {
    User user = TestFixtures.user(2L, UserRole.HELPER);
    when(users.findByPhone("9000000002")).thenReturn(Optional.of(user));
    when(encoder.matches("helper123", user.getPasswordHash())).thenReturn(true);
    var resp = auth.login(new LoginRequest("9000000002", "helper123", "FIELD", true), "ip");
    assertEquals(UserRole.HELPER, resp.user().role());
  }

  @Test
  void loginDefaultsToAdminMode() {
    User user = TestFixtures.user(1L, UserRole.ADMIN);
    when(users.findByPhone("9999999999")).thenReturn(Optional.of(user));
    when(encoder.matches(anyString(), anyString())).thenReturn(true);
    assertNotNull(auth.login(new LoginRequest("9999999999", "p", null, false), "ip").accessToken());
  }

  @Test
  void loginViaEmail() {
    User user = TestFixtures.user(1L, UserRole.ADMIN);
    when(users.findByPhone("admin@test.local")).thenReturn(Optional.empty());
    when(users.findByEmailIgnoreCase("admin@test.local")).thenReturn(Optional.of(user));
    when(encoder.matches("admin123", user.getPasswordHash())).thenReturn(true);
    assertEquals(
        UserRole.ADMIN,
        auth.login(new LoginRequest("admin@test.local", "admin123", "ADMIN", false), "ip")
            .user()
            .role());
  }

  @Test
  void updateProfilePhoneAndPassword() {
    User user = TestFixtures.user(1L, UserRole.ADMIN);
    when(users.findById(1L)).thenReturn(Optional.of(user));
    when(encoder.matches("oldpass12", user.getPasswordHash())).thenReturn(true);
    when(encoder.encode("newpass12")).thenReturn("encoded-new");
    when(users.findByPhone("9111111111")).thenReturn(Optional.empty());
    when(users.save(any())).thenAnswer(inv -> inv.getArgument(0));

    var dto =
        auth.updateProfile(
            1L,
            new ProfileUpdateRequest(null, "oldpass12", "9111111111", "newpass12", null));
    assertEquals("9111111111", dto.phone());
    assertEquals("encoded-new", user.getPasswordHash());
  }

  @Test
  void updateProfileRejectsShortPassword() {
    User user = TestFixtures.user(1L, UserRole.ADMIN);
    when(users.findById(1L)).thenReturn(Optional.of(user));
    when(encoder.matches("oldpass12", user.getPasswordHash())).thenReturn(true);
    assertThrows(
        ApiException.class,
        () ->
            auth.updateProfile(
                1L, new ProfileUpdateRequest(null, "oldpass12", null, "short", null)));
  }

  @Test
  void updateProfileRejectsSamePassword() {
    User user = TestFixtures.user(1L, UserRole.ADMIN);
    when(users.findById(1L)).thenReturn(Optional.of(user));
    when(encoder.matches("samepass1", user.getPasswordHash())).thenReturn(true);
    assertThrows(
        ApiException.class,
        () ->
            auth.updateProfile(
                1L, new ProfileUpdateRequest(null, "samepass1", null, "samepass1", null)));
  }

  @Test
  void updateProfileWrongCurrentPassword() {
    User user = TestFixtures.user(1L, UserRole.ADMIN);
    when(users.findById(1L)).thenReturn(Optional.of(user));
    when(encoder.matches(anyString(), anyString())).thenReturn(false);
    assertThrows(
        ApiException.class,
        () ->
            auth.updateProfile(
                1L, new ProfileUpdateRequest(null, "wrong", null, "newpass12", null)));
  }

  @Test
  void updateProfileAvatarClear() {
    User user = TestFixtures.user(1L, UserRole.ADMIN);
    user.setAvatarPath("/uploads/old.png");
    when(users.findById(1L)).thenReturn(Optional.of(user));
    when(avatars.persist(null, "/uploads/old.png")).thenReturn(null);
    when(users.save(any())).thenAnswer(inv -> inv.getArgument(0));
    var dto = auth.updateProfile(1L, new ProfileUpdateRequest(null, null, null, null, ""));
    assertEquals(null, dto.avatarPath());
  }

  @Test
  void updateProfilePhoneConflict() {
    User user = TestFixtures.user(1L, UserRole.ADMIN);
    User other = TestFixtures.user(2L, UserRole.HELPER);
    when(users.findById(1L)).thenReturn(Optional.of(user));
    when(encoder.matches(anyString(), anyString())).thenReturn(true);
    when(users.findByPhone("9000000002")).thenReturn(Optional.of(other));
    assertThrows(
        ApiException.class,
        () ->
            auth.updateProfile(
                1L, new ProfileUpdateRequest(null, "oldpass12", "9000000002", null, null)));
  }

  @Test
  void refreshGarbageToken() {
    assertThrows(ApiException.class, () -> auth.refresh("not-a-jwt"));
  }
}
