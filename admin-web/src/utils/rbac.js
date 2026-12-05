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
  HELPER: 'Field staff',
}

export function roleRank(role) {
  return RANK[role] || 0
}

export function canUseAdminWeb(role) {
  return role && role !== 'HELPER'
}

/** Field (mobile) app — helpers + desk admins; not accountant. */
export function canUseFieldApp(role) {
  return role === 'HELPER' || role === 'SUPERADMIN' || role === 'ADMIN'
}

export const APP_MODE_KEY = 'pa_app_mode'
export const APP_MODE_FIELD = 'FIELD'
export const APP_MODE_ADMIN = 'ADMIN'

export function readAppMode() {
  return localStorage.getItem(APP_MODE_KEY) || null
}

export function writeAppMode(mode) {
  if (mode) localStorage.setItem(APP_MODE_KEY, mode)
  else localStorage.removeItem(APP_MODE_KEY)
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
