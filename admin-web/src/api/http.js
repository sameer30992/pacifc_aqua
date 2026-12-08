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

http.interceptors.request.use((config) => {
  if (useBearerAuth()) {
    const token = getAccessToken()
    if (token) {
      config.headers = config.headers || {}
      config.headers.Authorization = `Bearer ${token}`
    }
  }
  return config
})

http.interceptors.response.use(
  (res) => res,
  async (error) => {
    const auth = useAuthStore()
    const status = error.response?.status
    const url = error.config?.url || ''
    if (
      status === 401 &&
      !error.config._retry &&
      !url.includes('/auth/login') &&
      !url.includes('/auth/signup') &&
      !url.includes('/auth/refresh') &&
      !url.includes('/auth/me')
    ) {
      error.config._retry = true
      try {
        if (useBearerAuth()) {
          const refresh = getRefreshToken()
          if (!refresh) throw new Error('no refresh')
          const { data } = await axios.post(
            `${apiBase}/auth/refresh`,
            { refreshToken: refresh },
            { withCredentials: true, headers: clientHeaders },
          )
          if (data?.accessToken) setTokens(data.accessToken, data.refreshToken || refresh)
          if (data?.user) auth.setUser(data.user)
        } else {
          const { data } = await axios.post(
            `${apiBase}/auth/refresh`,
            {},
            { withCredentials: true, headers: clientHeaders },
          )
          if (data?.user) auth.setUser(data.user)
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
