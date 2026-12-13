import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import http from '@/api/http'
import { useCustomersStore } from '@/stores/customers'
import { useHelpersStore } from '@/stores/helpers'
import { useProductsStore } from '@/stores/products'
import { isFieldTarget, useBearerAuth } from '@/utils/appTarget'
import { clearTokens, setTokens } from '@/utils/tokenStorage'
import {
  APP_MODE_ADMIN,
  APP_MODE_FIELD,
  APP_MODE_KEY,
  canUseAdminWeb,
  canUseFieldApp,
  readAppMode,
  writeAppMode,
} from '@/utils/rbac'

const USER_KEY = 'pa_user'

function clearLegacyTokens() {
  localStorage.removeItem('pa_access')
  localStorage.removeItem('pa_refresh')
}

clearLegacyTokens()

function defaultAppModeGuess() {
  if (isFieldTarget()) return APP_MODE_FIELD
  if (typeof navigator === 'undefined') return APP_MODE_ADMIN
  const ua = navigator.userAgent || ''
  const mobile = /Android|iPhone|iPad|iPod|Mobile/i.test(ua)
  return mobile ? APP_MODE_FIELD : APP_MODE_ADMIN
}

function applySessionTokens(data) {
  if (data?.accessToken) {
    setTokens(data.accessToken, data.refreshToken)
  }
}

export const useAuthStore = defineStore('auth', () => {
  const user = ref(JSON.parse(localStorage.getItem(USER_KEY) || 'null'))
  const bootstrapped = ref(false)
  const appMode = ref(readAppMode() || defaultAppModeGuess())

  const isLoggedIn = computed(() => !!user.value)
  const displayName = computed(() => user.value?.name || 'User')
  const role = computed(() => user.value?.role || null)

  function setUser(u) {
    user.value = u
    if (u) localStorage.setItem(USER_KEY, JSON.stringify(u))
    else localStorage.removeItem(USER_KEY)
  }

  function setAppMode(mode) {
    const m = mode === APP_MODE_FIELD ? APP_MODE_FIELD : APP_MODE_ADMIN
    appMode.value = m
    writeAppMode(m)
  }

  function clearSession() {
    user.value = null
    localStorage.removeItem(USER_KEY)
    localStorage.removeItem(APP_MODE_KEY)
    appMode.value = defaultAppModeGuess()
    clearLegacyTokens()
    clearTokens()
    try {
      useCustomersStore().clear()
      useHelpersStore().clear()
      useProductsStore().clear()
    } catch {
      /* pinia may not be ready during early boot */
    }
  }

  async function login(phoneOrEmail, password, mode) {
    const appModeBody =
      isFieldTarget() || mode === APP_MODE_FIELD ? APP_MODE_FIELD : APP_MODE_ADMIN
    const { data } = await http.post('/auth/login', {
      phoneOrEmail,
      password,
      appMode: appModeBody,
      returnTokens: useBearerAuth() || undefined,
    })
    applySessionTokens(data)
    setUser(data.user)
    setAppMode(appModeBody)
    bootstrapped.value = true
    return data.user
  }

  async function logout() {
    try {
      const { stopPushNotifications } = await import('@/services/pushNotifications')
      await stopPushNotifications()
    } catch {
      /* ignore */
    }
    try {
      await http.post('/auth/logout')
    } catch {
      /* ignore */
    }
    clearSession()
  }

  /** Restore session (cookies and/or Bearer). http client refreshes on 401 /auth/me. */
  async function bootstrap() {
    if (bootstrapped.value) return isLoggedIn.value
    bootstrapped.value = true
    try {
      const { data } = await http.get('/auth/me')
      setUser(data)
      if (!readAppMode()) {
        if (canUseFieldApp(data.role) && !canUseAdminWeb(data.role)) {
          setAppMode(APP_MODE_FIELD)
        } else if (!appMode.value) {
          setAppMode(defaultAppModeGuess())
        } else {
          writeAppMode(appMode.value)
        }
      } else {
        appMode.value = readAppMode()
      }
      return true
    } catch {
      // Only clear when refresh also failed (interceptor already tried).
      clearSession()
      return false
    }
  }

  function homeRouteName() {
    if (appMode.value === APP_MODE_FIELD && canUseFieldApp(role.value)) {
      return 'helper-home'
    }
    if (canUseAdminWeb(role.value)) return 'dashboard'
    if (canUseFieldApp(role.value)) return 'helper-home'
    return 'login'
  }

  return {
    user,
    role,
    bootstrapped,
    appMode,
    isLoggedIn,
    displayName,
    setUser,
    setAppMode,
    clearSession,
    login,
    logout,
    bootstrap,
    homeRouteName,
  }
})
