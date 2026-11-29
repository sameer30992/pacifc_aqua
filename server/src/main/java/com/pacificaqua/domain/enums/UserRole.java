package com.pacificaqua.domain.enums;

/**
 * RBAC ranks (higher can manage lower).
 * SUPERADMIN &gt; ADMIN &gt; ACCOUNTANT &gt; HELPER
 */
public enum UserRole {
  SUPERADMIN(100),
  ADMIN(80),
  ACCOUNTANT(60),
  HELPER(20);

  private final int rank;

  UserRole(int rank) {
    this.rank = rank;
  }

  public int rank() {
    return rank;
  }

  /** Desk / Admin Control shell. */
  public boolean canUseAdminWeb() {
    return this != HELPER;
  }

  /** Field (mobile) shell — helpers and desk admins; not accountant. */
  public boolean canUseFieldApp() {
    return this == HELPER || this == SUPERADMIN || this == ADMIN;
  }

  /** May open Employees module. */
  public boolean canManageStaff() {
    return this == SUPERADMIN || this == ADMIN || this == ACCOUNTANT;
  }

  /**
   * Actor may update/deactivate target user.
   * Superadmin may manage anyone; others only strictly lower ranks.
   */
  public boolean canManage(UserRole target) {
    if (target == null) return false;
    if (this == SUPERADMIN) return true;
    return this.rank > target.rank;
  }

  /** Actor may assign this role when creating/updating staff. */
  public boolean canAssign(UserRole newRole) {
    if (newRole == null) return false;
    if (this == SUPERADMIN) return true;
    if (this == ADMIN) return newRole != SUPERADMIN;
    if (this == ACCOUNTANT) return newRole == ACCOUNTANT || newRole == HELPER;
    return false;
  }
}
