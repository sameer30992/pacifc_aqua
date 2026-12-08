package com.pacificaqua.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pacificaqua.auth.RbacService;
import com.pacificaqua.common.ApiException;
import com.pacificaqua.common.AvatarStorageService;
import com.pacificaqua.domain.User;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.domain.enums.UserStatus;
import com.pacificaqua.repo.UserRepository;
import com.pacificaqua.test.SecurityTestSupport;
import com.pacificaqua.user.EmployeeDtos.EmployeeRequest;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmployeeServiceTest {


  @Mock UserRepository users;
  @Mock PasswordEncoder encoder;
  @Mock AvatarStorageService avatars;
  @Mock RbacService rbac;

  @InjectMocks EmployeeService service;

  @BeforeEach
  void auth() {
    SecurityTestSupport.authenticate(SecurityTestSupport.admin());
    when(rbac.actor()).thenReturn(SecurityTestSupport.admin());
    doNothing().when(rbac).requireCanManageStaff();
    doNothing().when(rbac).requireCanEditStaff();
    doNothing().when(rbac).requireCanAssign(any());
    doNothing().when(rbac).requireCanManage(any());
    doNothing().when(rbac).requireCanManageUser(any(), any());
  }

  @AfterEach
  void clear() {
    SecurityTestSupport.clear();
  }

  @Test
  void listAndHelpers() {
    User h = user(2L, UserRole.HELPER);
    when(users.search(null, UserRole.HELPER, UserStatus.ACTIVE)).thenReturn(List.of(h));
    assertEquals(1, service.listActiveHelpers().size());
  }

  @Test
  void listPage() {
    when(users.searchPage(any(), any(), any(), any(Pageable.class)))
        .thenReturn(new PageImpl<>(List.of()));
    assertEquals(0, service.listPage(null, null, null, 0, 20).content().size());
  }

  @Test
  void createRejectsShortPassword() {
    var req = new EmployeeRequest("A", "9001", null, UserRole.HELPER, "short", null);
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createRejectsDuplicatePhone() {
    when(users.existsByPhone("9001")).thenReturn(true);
    var req = new EmployeeRequest("A", "9001", null, UserRole.HELPER, "password1", null);
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void createSuccess() {
    when(users.existsByPhone("9001")).thenReturn(false);
    when(encoder.encode("password1")).thenReturn("enc");
    when(avatars.persist(any(), any())).thenReturn(null);
    when(users.save(any(User.class))).thenAnswer(inv -> {
      User u = inv.getArgument(0);
      u.setId(10L);
      return u;
    });
    var req = new EmployeeRequest("A", "9001", null, UserRole.HELPER, "password1", null);
    assertEquals(10L, service.create(req).id());
  }

  @Test
  void updateNotFound() {
    when(users.findById(1L)).thenReturn(Optional.empty());
    var req = new EmployeeRequest("A", "9001", null, UserRole.HELPER, null, null);
    assertThrows(ApiException.class, () -> service.update(1L, req));
  }

  @Test
  void resetPasswordTooShort() {
    User u = user(3L, UserRole.HELPER);
    when(users.findById(3L)).thenReturn(Optional.of(u));
    assertThrows(ApiException.class, () -> service.resetPassword(3L, "abc"));
  }

  @Test
  void listEmployees() {
    User h = user(2L, UserRole.HELPER);
    when(users.search(null, null, null)).thenReturn(List.of(h));
    assertEquals(1, service.list(null, null, null).size());
  }

  @Test
  void createRejectsDuplicateEmail() {
    when(users.existsByPhone("9001")).thenReturn(false);
    when(users.existsByEmailIgnoreCase("a@b.com")).thenReturn(true);
    var req =
        new EmployeeRequest("A", "9001", "a@b.com", UserRole.HELPER, "password1", null);
    assertThrows(ApiException.class, () -> service.create(req));
  }

  @Test
  void updateSuccessWithPassword() {
    User u = user(3L, UserRole.HELPER);
    when(users.findById(3L)).thenReturn(Optional.of(u));
    when(users.findByPhone("9003")).thenReturn(Optional.empty());
    when(encoder.encode("newpass12")).thenReturn("enc");
    when(avatars.persist(any(), any())).thenReturn(null);
    when(users.save(u)).thenReturn(u);
    var req = new EmployeeRequest("New", "9003", null, UserRole.HELPER, "newpass12", null);
    assertEquals("New", service.update(3L, req).name());
  }

  @Test
  void updateRejectsInvalidEmail() {
    User u = user(3L, UserRole.HELPER);
    when(users.findById(3L)).thenReturn(Optional.of(u));
    when(users.findByPhone("9003")).thenReturn(Optional.empty());
    var req = new EmployeeRequest("New", "9003", "not-email", UserRole.HELPER, null, null);
    assertThrows(ApiException.class, () -> service.update(3L, req));
  }

  @Test
  void updateRejectsDuplicatePhone() {
    User u = user(3L, UserRole.HELPER);
    User other = user(4L, UserRole.HELPER);
    when(users.findById(3L)).thenReturn(Optional.of(u));
    when(users.findByPhone("9004")).thenReturn(Optional.of(other));
    var req = new EmployeeRequest("New", "9004", null, UserRole.HELPER, null, null);
    assertThrows(ApiException.class, () -> service.update(3L, req));
  }

  @Test
  void resetPasswordSuccess() {
    User u = user(3L, UserRole.HELPER);
    when(users.findById(3L)).thenReturn(Optional.of(u));
    when(encoder.encode("longpass1")).thenReturn("enc");
    when(users.save(u)).thenReturn(u);
    service.resetPassword(3L, "longpass1");
    verify(encoder).encode("longpass1");
  }

  @Test
  void setStatusDeactivatesHelper() {
    User u = user(3L, UserRole.HELPER);
    when(users.findById(3L)).thenReturn(Optional.of(u));
    when(users.save(u)).thenReturn(u);
    assertEquals(UserStatus.INACTIVE, service.setStatus(3L, UserStatus.INACTIVE).status());
  }

  @Test
  void setStatusBlocksSelfSuperadminDeactivate() {
    User u = user(1L, UserRole.SUPERADMIN);
    when(users.findById(1L)).thenReturn(Optional.of(u));
    assertThrows(ApiException.class, () -> service.setStatus(1L, UserStatus.INACTIVE));
  }

  @Test
  void listDelegatesToSearch() {
    when(users.search("q", UserRole.ADMIN, UserStatus.ACTIVE)).thenReturn(List.of(user(2L, UserRole.ADMIN)));
    assertEquals(1, service.list("q", UserRole.ADMIN, UserStatus.ACTIVE).size());
  }

  @Test
  void updateSuccessWithPasswordAndRoleChange() {
    User existing = user(3L, UserRole.HELPER);
    when(users.findById(3L)).thenReturn(Optional.of(existing));
    when(users.findByPhone("9003")).thenReturn(Optional.of(existing));
    when(encoder.encode("password99")).thenReturn("enc2");
    when(avatars.persist(any(), any())).thenReturn("/uploads/a.png");
    when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    var req =
        new EmployeeRequest("Renamed", "9003", "ok@x.com", UserRole.ACCOUNTANT, "password99", "data:x");
    var dto = service.update(3L, req);
    assertEquals("Renamed", dto.name());
    assertEquals(UserRole.ACCOUNTANT, dto.role());
  }

  @Test
  void updateRejectsPhoneConflict() {
    User existing = user(3L, UserRole.HELPER);
    User other = user(9L, UserRole.HELPER);
    when(users.findById(3L)).thenReturn(Optional.of(existing));
    when(users.findByPhone("9999")).thenReturn(Optional.of(other));
    var req = new EmployeeRequest("A", "9999", null, UserRole.HELPER, null, null);
    assertThrows(ApiException.class, () -> service.update(3L, req));
  }

  @Test
  void updateRejectsShortPassword() {
    User existing = user(3L, UserRole.HELPER);
    when(users.findById(3L)).thenReturn(Optional.of(existing));
    when(users.findByPhone("9003")).thenReturn(Optional.of(existing));
    when(avatars.persist(any(), any())).thenReturn(null);
    var req = new EmployeeRequest("A", "9003", null, UserRole.HELPER, "short", null);
    assertThrows(ApiException.class, () -> service.update(3L, req));
  }

  @Test
  void setStatusSuccess() {
    User u = user(3L, UserRole.HELPER);
    when(users.findById(3L)).thenReturn(Optional.of(u));
    when(users.save(u)).thenReturn(u);
    assertEquals(UserStatus.INACTIVE, service.setStatus(3L, UserStatus.INACTIVE).status());
  }

  private static User user(Long id, UserRole role) {
    User u = new User();
    u.setId(id);
    u.setName("U");
    u.setPhone("9" + id);
    u.setRole(role);
    u.setStatus(UserStatus.ACTIVE);
    return u;
  }

}
