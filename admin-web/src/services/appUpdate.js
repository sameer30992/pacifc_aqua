import { App } from '@capacitor/app'
import { Browser } from '@capacitor/browser'
import http from '@/api/http'
import { isNativeShell } from '@/utils/appTarget'

const DISMISS_KEY = 'pa_update_dismissed_code'

function apiBase() {
  return (import.meta.env.VITE_API_BASE || '').replace(/\/$/, '')
}

function absoluteApkUrl(apkUrl) {
  if (!apkUrl) return null
  if (/^https?:\/\//i.test(apkUrl)) return apkUrl
  const base = apiBase()
  const path = apkUrl.startsWith('/') ? apkUrl : `/${apkUrl}`
  return base ? `${base}${path}` : path
}

export async function getLocalAppInfo() {
  if (!isNativeShell()) {
    return { version: 'web', build: '0', id: 'web' }
  }
  try {
    return await App.getInfo()
  } catch {
    return { version: '?', build: '0', id: '?' }
  }
}

/**
 * @returns {Promise<null | {
 *   localVersion: string,
 *   localCode: number,
 *   versionCode: number,
 *   versionName: string,
 *   apkUrl: string,
 *   forceUpdate: boolean,
 *   releaseNotes: string|null,
 * }>}
 */
export async function checkForAppUpdate({ ignoreDismissed = false } = {}) {
  if (!isNativeShell()) return null

  const info = await getLocalAppInfo()
  const localCode = Number.parseInt(String(info.build || '0'), 10) || 0

  const { data } = await http.get('/app/updates/android')
  const remoteCode = Number(data?.versionCode) || 0
  const apkUrl = absoluteApkUrl(data?.apkUrl)
  if (!remoteCode || remoteCode <= localCode || !apkUrl) return null

  if (!ignoreDismissed && !data?.forceUpdate) {
    const dismissed = Number(sessionStorage.getItem(DISMISS_KEY) || '0')
    if (dismissed === remoteCode) return null
  }

  return {
    localVersion: info.version || String(localCode),
    localCode,
    versionCode: remoteCode,
    versionName: data.versionName || String(remoteCode),
    apkUrl,
    forceUpdate: !!data.forceUpdate,
    releaseNotes: data.releaseNotes || null,
  }
}

export function dismissAppUpdate(versionCode) {
  sessionStorage.setItem(DISMISS_KEY, String(versionCode || 0))
}

export async function openAppUpdateDownload(apkUrl) {
  if (!apkUrl) return
  if (isNativeShell()) {
    await Browser.open({ url: apkUrl })
    return
  }
  window.open(apkUrl, '_blank', 'noopener,noreferrer')
}
