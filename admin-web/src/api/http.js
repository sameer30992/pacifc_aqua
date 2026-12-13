import axios from 'axios'
import { useAuthStore } from '@/stores/auth'
import { useBearerAuth } from '@/utils/appTarget'
import { clearTokens, getAccessToken, getRefreshToken, setTokens } from '@/utils/tokenStorage'

/**
 * Same-origin client in browser (Vite/nginx proxy).
 * Field APK / native: VITE_API_BASE + Bearer JWT (returnTokens login).
 */
const clientHeaders = {
  'Content-Type': 'application/json',
  'X-Requested-With': 'XMLHttpRequest',
}

const apiBase = (import.meta.env.VITE_API_BASE || '').replace(/\/$/, '')

const http = axios.create({
  baseURL: apiBase,
  withCredentials: true,
  headers: clientHeaders,
})

/**
 * Cap concurrent GETs so the Oracle Micro VM (≈1GB) is not stampeded on boot.
 * Mutations stay unrestricted.
 */
const MAX_PARALLEL_GETS = 3
let activeGets = 0
const getWaitQueue = []

function acquireGetSlot() {
  if (activeGets < MAX_PARALLEL_GETS) {
    activeGets++
    return Promise.resolve()
  }
  return new Promise((resolve) => getWaitQueue.push(resolve)).then(() => {
    activeGets++
  })
}

function releaseGetSlot() {
  activeGets = Math.max(0, activeGets - 1)
  const next = getWaitQueue.shift()
  if (next) next()
}

http.interceptors.request.use(async (config) => {
  if (useBearerAuth()) {
    const token = getAccessToken()
    if (token) {
      config.headers = config.headers || {}
      config.headers.Authorization = `Bearer ${token}`
    }
  }
  const method = String(config.method || 'get').toLowerCase()
  if (method === 'get') {
    config.__paGetSlot = true
    await acquireGetSlot()
  }
  return config
})

/** Single in-flight refresh so parallel 401s don't stampede / clear session. */
let refreshPromise = null

async function refreshSession() {
  if (refreshPromise) return refreshPromise
  const auth = useAuthStore()
  refreshPromise = (async () => {
    if (useBearerAuth()) {
      const refresh = getRefreshToken()
      if (!refresh) throw new Error('no refresh')
      const { data } = await axios.post(
        `${apiBase || ''}/auth/refresh`,
        { refreshToken: refresh },
        { withCredentials: true, headers: clientHeaders },
      )
      if (data?.accessToken) setTokens(data.accessToken, data.refreshToken || refresh)
      if (data?.user) auth.setUser(data.user)
      return data
    }
    const { data } = await axios.post(
      `${apiBase || ''}/auth/refresh`,
      {},
      { withCredentials: true, headers: clientHeaders },
    )
    if (data?.user) auth.setUser(data.user)
    return data
  })().finally(() => {
    refreshPromise = null
  })
  return refreshPromise
}

http.interceptors.response.use(
  (res) => {
    if (res.config?.__paGetSlot) releaseGetSlot()
    return res
  },
  async (error) => {
    if (error.config?.__paGetSlot && !error.config._paSlotReleased) {
      error.config._paSlotReleased = true
      releaseGetSlot()
    }
    const auth = useAuthStore()
    const status = error.response?.status
    const url = error.config?.url || ''
    // Must refresh on /auth/me too — app bootstrap hits it first after access JWT expires.
    if (
      status === 401 &&
      error.config &&
      !error.config._retry &&
      !url.includes('/auth/login') &&
      !url.includes('/auth/signup') &&
      !url.includes('/auth/refresh')
    ) {
      error.config._retry = true
      try {
        const data = await refreshSession()
        // Skip a second /auth/me round-trip — refresh already returned the user.
        if (url.includes('/auth/me') && data?.user) {
          return {
            data: data.user,
            status: 200,
            statusText: 'OK',
            headers: {},
            config: error.config,
            request: error.request,
          }
        }
        return http(error.config)
      } catch {
        clearTokens()
        auth.clearSession()
        if (!window.location.pathname.startsWith('/login')) {
          window.location.href = '/login'
        }
      }
    }
    return Promise.reject(error)
  },
)

export default http
