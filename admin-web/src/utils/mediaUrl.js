/** Absolute API origin for Capacitor / field APK (empty in browser → Vite proxy). */
function apiBase() {
  return (import.meta.env.VITE_API_BASE || '').replace(/\/$/, '')
}

function isNativeApp() {
  try {
    return !!(globalThis.Capacitor?.isNativePlatform?.() || globalThis.Capacitor?.isNative === true)
  } catch {
    return false
  }
}

function isUploadPath(path) {
  return (
    path.startsWith('/uploads/') ||
    path.startsWith('/uploads') ||
    /^\/?uploads\//i.test(path)
  )
}

/**
 * Rewrite absolute localhost / loopback upload URLs to the current API base
 * (DB or older clients may have stored http://127.0.0.1:8080/uploads/…).
 */
function rewriteLoopbackUpload(url) {
  const base = apiBase()
  if (!base) return url
  try {
    const u = new URL(url)
    const host = u.hostname.toLowerCase()
    const isLoopback =
      host === 'localhost' ||
      host === '127.0.0.1' ||
      host === '0.0.0.0' ||
      host === '::1'
    if (!isLoopback) return url
    if (!isUploadPath(u.pathname)) return url
    return `${base}${u.pathname}${u.search || ''}`
  } catch {
    return url
  }
}

/**
 * Resolve avatar / product / upload paths for both browser and native WebView.
 * `/uploads/...` lives on the Spring server; relative `/assets/...` ships in the APK.
 */
export function resolveMediaUrl(path) {
  if (!path) return ''
  if (/^data:/i.test(path) || /^blob:/i.test(path)) {
    return path
  }

  if (/^https?:\/\//i.test(path)) {
    return rewriteLoopbackUpload(path)
  }

  let normalized = String(path).trim()
  if (!normalized) return ''
  if (!normalized.startsWith('/')) {
    normalized = `/${normalized.replace(/^\.\//, '')}`
  }

  const base = apiBase()
  const isUpload = isUploadPath(normalized)

  // Native WebView cannot load relative /uploads from the app shell origin
  if (isUpload && base) {
    return `${base}${normalized}`
  }
  if (isUpload && isNativeApp() && !base) {
    console.warn('[mediaUrl] VITE_API_BASE missing; upload may fail on native:', normalized)
    return normalized
  }

  return normalized
}

export function mediaApiBase() {
  return apiBase()
}
