package com.pacificaqua.domain.enums;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class UserRoleTest {

  @Test
  void displayLabels() {
    assertEquals("Field staff", UserRole.HELPER.displayLabel());
    assertEquals("Superadmin", UserRole.SUPERADMIN.displayLabel());
    assertEquals("Admin", UserRole.ADMIN.displayLabel());
    assertEquals("Accountant", UserRole.ACCOUNTANT.displayLabel());
  }

  @Test
  void shellAccess() {
    assertTrue(UserRole.HELPER.isFieldStaff());
    assertFalse(UserRole.ADMIN.isFieldStaff());
    assertFalse(UserRole.HELPER.canUseAdminWeb());
    assertTrue(UserRole.ADMIN.canUseAdminWeb());
    assertTrue(UserRole.HELPER.canUseFieldApp());
    assertTrue(UserRole.SUPERADMIN.canUseFieldApp());
    assertFalse(UserRole.ACCOUNTANT.canUseFieldApp());
  }

  @Test
  void staffManagement() {
    assertTrue(UserRole.SUPERADMIN.canManageStaff());
    assertTrue(UserRole.ACCOUNTANT.canManageStaff());
    assertFalse(UserRole.HELPER.canManageStaff());
  }

  @Test
  void canManageRanks() {
    assertTrue(UserRole.SUPERADMIN.canManage(UserRole.ADMIN));
    assertTrue(UserRole.ADMIN.canManage(UserRole.HELPER));
    assertFalse(UserRole.ADMIN.canManage(UserRole.SUPERADMIN));
    assertFalse(UserRole.HELPER.canManage(UserRole.HELPER));
    assertFalse(UserRole.ADMIN.canManage(null));
  }

  @Test
  void canAssign() {
    assertTrue(UserRole.SUPERADMIN.canAssign(UserRole.SUPERADMIN));
    assertTrue(UserRole.ADMIN.canAssign(UserRole.HELPER));
    assertFalse(UserRole.ADMIN.canAssign(UserRole.SUPERADMIN));
    assertTrue(UserRole.ACCOUNTANT.canAssign(UserRole.HELPER));
    assertFalse(UserRole.ACCOUNTANT.canAssign(UserRole.ADMIN));
    assertFalse(UserRole.HELPER.canAssign(UserRole.HELPER));
    assertFalse(UserRole.ADMIN.canAssign(null));
  }

  @Test
  void ranksOrdered() {
    assertTrue(UserRole.SUPERADMIN.rank() > UserRole.ADMIN.rank());
    assertTrue(UserRole.ADMIN.rank() > UserRole.ACCOUNTANT.rank());
    assertTrue(UserRole.ACCOUNTANT.rank() > UserRole.HELPER.rank());
  }
}
