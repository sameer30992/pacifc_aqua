/** Client-side mirrors of server UserRole ranks (UX only — API enforces). */

const RANK = {
  SUPERADMIN: 100,
  ADMIN: 80,
  ACCOUNTANT: 60,
  HELPER: 20,
}

export const ROLE_LABELS = {
  SUPERADMIN: 'Super admin',
  ADMIN: 'Admin',
  ACCOUNTANT: 'Accountant',
  HELPER: 'Helper',
}

export function roleRank(role) {
  return RANK[role] || 0
}

export function canUseAdminWeb(role) {
  return role && role !== 'HELPER'
}

export function canManageStaff(role) {
  return role === 'SUPERADMIN' || role === 'ADMIN' || role === 'ACCOUNTANT'
}

/** Edit / deactivate employees — superadmin & admin only (not accountant/helper). */
export function canEditStaff(role) {
  return role === 'SUPERADMIN' || role === 'ADMIN'
}

/** Actor may edit/deactivate target. */
export function canManageRole(actorRole, targetRole) {
  if (!canEditStaff(actorRole) || !targetRole) return false
  if (actorRole === 'SUPERADMIN') return true
  return roleRank(actorRole) > roleRank(targetRole)
}

/** Roles the actor may assign when creating/editing staff. */
export function assignableRoles(actorRole) {
  if (actorRole === 'SUPERADMIN') {
    return ['SUPERADMIN', 'ADMIN', 'ACCOUNTANT', 'HELPER']
  }
  if (actorRole === 'ADMIN') {
    return ['ADMIN', 'ACCOUNTANT', 'HELPER']
  }
  if (actorRole === 'ACCOUNTANT') {
    return ['ACCOUNTANT', 'HELPER']
  }
  return []
}
