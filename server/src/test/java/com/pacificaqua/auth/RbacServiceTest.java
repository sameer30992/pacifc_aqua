package com.pacificaqua.auth;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.enums.UserRole;
import com.pacificaqua.support.TestFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RbacServiceTest {
  private final RbacService rbac = new RbacService();

  @BeforeEach
  void setUp() {
    TestFixtures.clearAuth();
  }

  @AfterEach
  void tearDown() {
    TestFixtures.clearAuth();
  }

  @Test
  void requireAdminWebBlocksHelper() {
    TestFixtures.authenticate(UserRole.HELPER);
    assertThrows(ApiException.class, rbac::requireAdminWeb);
  }

  @Test
  void requireAdminWebAllowsAdmin() {
    TestFixtures.authenticate(UserRole.ADMIN);
    assertDoesNotThrow(rbac::requireAdminWeb);
  }

  @Test
  void requireCanManageStaff() {
    TestFixtures.authenticate(UserRole.HELPER);
    assertThrows(ApiException.class, rbac::requireCanManageStaff);
    TestFixtures.authenticate(UserRole.ACCOUNTANT);
    assertDoesNotThrow(rbac::requireCanManageStaff);
  }

  @Test
  void requireCanEditStaff() {
    TestFixtures.authenticate(UserRole.ACCOUNTANT);
    assertThrows(ApiException.class, rbac::requireCanEditStaff);
    TestFixtures.authenticate(UserRole.ADMIN);
    assertDoesNotThrow(rbac::requireCanEditStaff);
  }

  @Test
  void requireCanManageAndAssign() {
    TestFixtures.authenticate(UserRole.ADMIN);
    assertDoesNotThrow(() -> rbac.requireCanManage(UserRole.HELPER));
    assertThrows(ApiException.class, () -> rbac.requireCanManage(UserRole.SUPERADMIN));
    assertDoesNotThrow(() -> rbac.requireCanAssign(UserRole.HELPER));
    assertThrows(ApiException.class, () -> rbac.requireCanAssign(UserRole.SUPERADMIN));
  }

  @Test
  void requireCanManageUserAllowsSuperadminSelf() {
    var user = TestFixtures.user(1L, UserRole.SUPERADMIN);
    TestFixtures.authenticate(user);
    assertDoesNotThrow(() -> rbac.requireCanManageUser(1L, UserRole.SUPERADMIN));
  }

  @Test
  void requireCanManageUserDelegatesForOthers() {
    TestFixtures.authenticate(UserRole.ADMIN);
    assertThrows(ApiException.class, () -> rbac.requireCanManageUser(99L, UserRole.SUPERADMIN));
  }
}
