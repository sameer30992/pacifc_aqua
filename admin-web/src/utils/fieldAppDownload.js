/**
 * Public download helpers for the field Android APK (admin QR + landing page).
 */

export function apiOrigin() {
  const fromEnv = String(import.meta.env.VITE_API_BASE || import.meta.env.VITE_PUBLIC_ORIGIN || '')
    .trim()
    .replace(/\/$/, '')
  if (fromEnv) return fromEnv
  if (typeof window !== 'undefined' && window.location?.origin) {
    return window.location.origin.replace(/\/$/, '')
  }
  return ''
}

/** Origin phones can reach (avoid localhost in QR codes when possible). */
export function publicShareOrigin() {
  const origin = apiOrigin()
  if (origin && !/localhost|127\.0\.0\.1/i.test(origin)) return origin
  if (typeof window !== 'undefined' && window.location?.origin) {
    const here = window.location.origin.replace(/\/$/, '')
    if (!/localhost|127\.0\.0\.1/i.test(here)) return here
  }
  return origin
}

export function absoluteUrl(pathOrUrl, origin = publicShareOrigin()) {
  if (!pathOrUrl) return ''
  if (/^https?:\/\//i.test(pathOrUrl)) return pathOrUrl
  const path = pathOrUrl.startsWith('/') ? pathOrUrl : `/${pathOrUrl}`
  const base = (origin || '').replace(/\/$/, '')
  return base ? `${base}${path}` : path
}

export function fieldAppLandingUrl(origin = publicShareOrigin()) {
  return absoluteUrl('/get-field-app', origin)
}

function fetchOrigin() {
  const api = apiOrigin()
  if (api) return api
  if (typeof window !== 'undefined' && window.location?.origin) {
    return window.location.origin.replace(/\/$/, '')
  }
  return ''
}

/**
 * @returns {Promise<{
 *   versionCode: number,
 *   versionName: string,
 *   apkPath: string,
 *   apkUrl: string,
 *   landingUrl: string,
 *   forceUpdate: boolean,
 *   releaseNotes: string|null,
 * }|null>}
 */
export async function fetchLatestFieldRelease() {
  const share = publicShareOrigin() || fetchOrigin()
  const endpoint = absoluteUrl('/app/updates/android', fetchOrigin())
  const res = await fetch(endpoint, {
    headers: { Accept: 'application/json', 'X-Requested-With': 'XMLHttpRequest' },
  })
  if (!res.ok) throw new Error(`Update check failed (${res.status})`)
  const data = await res.json()
  const apkPath = data?.apkUrl || ''
  const versionCode = Number(data?.versionCode) || 0
  if (!versionCode || !apkPath) return null
  return {
    versionCode,
    versionName: data.versionName || String(versionCode),
    apkPath,
    apkUrl: absoluteUrl(apkPath, share),
    landingUrl: fieldAppLandingUrl(share),
    forceUpdate: !!data.forceUpdate,
    releaseNotes: data.releaseNotes || null,
  }
}
