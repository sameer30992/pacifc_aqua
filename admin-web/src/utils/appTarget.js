/** Build / runtime target for Admin Control vs Field APK. */

export const APP_TARGET =
  (typeof import.meta !== 'undefined' && import.meta.env?.VITE_APP_TARGET) || 'admin'

export function isFieldTarget() {
  return APP_TARGET === 'field'
}

/** True inside Capacitor Android/iOS WebView. */
export function isNativeShell() {
  if (typeof window === 'undefined') return false
  return !!(window.Capacitor?.isNativePlatform?.() || window.Capacitor?.isNative === true)
}

/** Native field APK needs JWTs in local storage (cookies don't cross capacitor:// → API). */
export function useBearerAuth() {
  return isFieldTarget() || isNativeShell()
}
