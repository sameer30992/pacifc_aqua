package com.pacificaqua.domain.enums;

/**
 * RBAC ranks (higher can manage lower).
 * SUPERADMIN &gt; ADMIN &gt; ACCOUNTANT &gt; HELPER (Field staff)
 */
public enum UserRole {
  SUPERADMIN(100),
  ADMIN(80),
  ACCOUNTANT(60),
  /** Field staff — product label; enum value kept as HELPER for DB/API compat. */
  HELPER(20);

  private final int rank;

  UserRole(int rank) {
    this.rank = rank;
  }

  public int rank() {
    return rank;
  }

  /** Product label for UI. */
  public String displayLabel() {
    return this == HELPER ? "Field staff" : name().charAt(0) + name().substring(1).toLowerCase().replace('_', ' ');
  }

  /** Field delivery crew (driver/helper labels are day assignments, not roles). */
  public boolean isFieldStaff() {
    return this == HELPER;
  }

  /** Desk / Admin Control shell. */
  public boolean canUseAdminWeb() {
    return this != HELPER;
  }

  /** Field (mobile) shell — Field staff and desk admins; not accountant. */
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
