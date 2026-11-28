package com.pacificaqua.auth;

import com.pacificaqua.common.ApiException;
import com.pacificaqua.domain.enums.UserRole;
import org.springframework.stereotype.Service;

@Service
public class RbacService {

  public UserPrincipal actor() {
    return SecurityUtils.requireUser();
  }

  public void requireAdminWeb() {
    UserPrincipal p = actor();
    if (!p.getRole().canUseAdminWeb()) {
      throw ApiException.forbidden("Helpers must use the mobile app");
    }
  }

  public void requireCanManageStaff() {
    UserPrincipal p = actor();
    if (!p.getRole().canManageStaff()) {
      throw ApiException.forbidden("Not allowed to manage employees");
    }
  }

  /** Edit / activate / deactivate staff — superadmin & admin only. */
  public void requireCanEditStaff() {
    UserPrincipal p = actor();
    UserRole role = p.getRole();
    if (role != UserRole.SUPERADMIN && role != UserRole.ADMIN) {
      throw ApiException.forbidden("Only admin can edit or deactivate employees");
    }
  }

  public void requireCanManage(UserRole targetRole) {
    UserPrincipal p = actor();
    if (!p.getRole().canManage(targetRole)) {
      throw ApiException.forbidden("You cannot modify a " + label(targetRole) + " account");
    }
  }

  public void requireCanAssign(UserRole newRole) {
    UserPrincipal p = actor();
    if (!p.getRole().canAssign(newRole)) {
      throw ApiException.forbidden("You cannot assign role " + label(newRole));
    }
  }

  /** Block editing yourself into a locked state via role demotion rules — still allow self update of own profile fields if canManage self. */
  public void requireCanManageUser(Long targetId, UserRole targetRole) {
    UserPrincipal p = actor();
    if (p.getId().equals(targetId) && p.getRole() == UserRole.SUPERADMIN) {
      return; // superadmin may edit self
    }
    requireCanManage(targetRole);
  }

  private static String label(UserRole role) {
    return role == null ? "user" : role.name().toLowerCase().replace('_', ' ');
  }
}
