package com.pacificaqua.rolling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pacificaqua.domain.enums.RollingType;
import com.pacificaqua.domain.enums.UserRole;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;

class RollingRbacTest {

  @Test
  void fieldStaffLabelAndShellAccess() {
    assertEquals("Field staff", UserRole.HELPER.displayLabel());
    assertTrue(UserRole.HELPER.isFieldStaff());
    assertTrue(UserRole.HELPER.canUseFieldApp());
    assertFalse(UserRole.HELPER.canUseAdminWeb());
    assertFalse(UserRole.ACCOUNTANT.canUseFieldApp());
  }

  @Test
  void rollingTypesExist() {
    assertEquals(2, RollingType.values().length);
  }

  @Test
  void createRollingIsDeskOnly() throws Exception {
    Method create = RollingController.class.getMethod("create", RollingDtos.UpsertRollingRequest.class);
    PreAuthorize auth = create.getAnnotation(PreAuthorize.class);
    assertTrue(auth.value().contains("ADMIN"));
    assertFalse(auth.value().contains("'HELPER'"));
  }

  @Test
  void loadSessionAllowsFieldStaff() throws Exception {
    Method load =
        RollingController.class.getMethod(
            "load", Long.class, RollingDtos.LoadSessionRequest.class);
    PreAuthorize auth = load.getAnnotation(PreAuthorize.class);
    assertTrue(auth.value().contains("HELPER"));
    assertTrue(load.isAnnotationPresent(PostMapping.class));
  }
}
