<script setup>
import { computed, inject, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useSyncQueueStore } from '@/stores/syncQueue'
import PaAvatar from '@/components/PaAvatar.vue'
import { APP_MODE_ADMIN, canUseAdminWeb } from '@/utils/rbac'
import { isNativeShell } from '@/utils/appTarget'
import {
  checkForAppUpdate,
  getLocalAppInfo,
  openAppUpdateDownload,
} from '@/services/appUpdate'

const router = useRouter()
const auth = useAuthStore()
const sync = useSyncQueueStore()
const { t, showGlassToast, promptAppUpdate } = inject('fieldUi')

const isNative = isNativeShell()
const versionLabel = ref('')
const updateBusy = ref(false)

const syncDetail = computed(() =>
  sync.pendingCount ? t('syncDetail', { n: sync.pendingCount }) : t('syncIdle'),
)

onMounted(async () => {
  if (!isNative) {
    versionLabel.value = t('appVersionWeb')
    return
  }
  const info = await getLocalAppInfo()
  versionLabel.value = t('appVersion', {
    name: info.version || '?',
    code: info.build || '?',
  })
})

async function retry() {
  const r = await sync.flush()
  if (r.ok || !r.fail) showGlassToast(t('syncStatus'), t('syncIdle'))
  else showGlassToast(t('syncStatus'), sync.lastError || 'Failed', 'is-error')
}

async function checkUpdate() {
  if (!isNative || updateBusy.value) return
  updateBusy.value = true
  try {
    const update = await checkForAppUpdate({ ignoreDismissed: true })
    if (!update) {
      showGlassToast(t('updateAvailableTitle'), t('updateUpToDate'))
      return
    }
    if (typeof promptAppUpdate === 'function') promptAppUpdate(update)
    else await openAppUpdateDownload(update.apkUrl)
  } catch {
    showGlassToast(t('updateAvailableTitle'), t('updateCheckFailed'), 'is-error')
  } finally {
    updateBusy.value = false
  }
}

async function logout() {
  await auth.logout()
  router.push({ name: 'login' })
}

function switchAdmin() {
  if (!canUseAdminWeb(auth.role)) return
  auth.setAppMode(APP_MODE_ADMIN)
  router.push({ name: 'dashboard' })
}
</script>

<template>
  <div class="screen active">
    <h2 class="screen-title">{{ t('more') }}</h2>
    <div class="list-card">
      <button type="button" class="sale-row tap-row" @click="router.push({ name: 'helper-plant-out' })">
        <strong>{{ t('plantOutTitle') }}</strong>
      </button>
      <button type="button" class="sale-row tap-row" @click="router.push({ name: 'helper-plant-in' })">
        <strong>{{ t('plantInTitle') }}</strong>
      </button>
      <button type="button" class="sale-row tap-row" @click="router.push({ name: 'helper-customers' })">
        <div>
          <strong>{{ t('customers') }}</strong>
          <small>{{ t('customersHint') }}</small>
        </div>
      </button>
      <button type="button" class="sale-row tap-row" @click="router.push({ name: 'helper-products' })">
        <div>
          <strong>{{ t('products') }}</strong>
          <small>{{ t('productsHint') }}</small>
        </div>
      </button>
    </div>

    <div class="list-card" style="margin-top: 0.65rem; padding: 0.75rem">
      <strong>{{ t('syncStatus') }}</strong>
      <p class="muted" style="margin: 0.25rem 0 0.55rem">{{ syncDetail }}</p>
      <button type="button" class="btn btn-ghost btn-sm" @click="retry">{{ t('retrySync') }}</button>
    </div>

    <div class="list-card" style="margin-top: 0.65rem; padding: 0.75rem">
      <strong>{{ t('updateAvailableTitle') }}</strong>
      <p class="muted" style="margin: 0.25rem 0 0.55rem">{{ versionLabel }}</p>
      <button
        v-if="isNative"
        type="button"
        class="btn btn-ghost btn-sm"
        :disabled="updateBusy"
        @click="checkUpdate"
      >
        {{ updateBusy ? t('updateChecking') : t('updateCheckBtn') }}
      </button>
    </div>

    <div class="list-card" style="margin-top: 0.65rem">
      <button type="button" class="sale-row tap-row has-avatar" @click="router.push({ name: 'helper-profile', query: { from: 'helper-more' } })">
        <PaAvatar :name="auth.user?.name" :photo="auth.user?.avatarPath" kind="user" size="sm" />
        <div>
          <strong>{{ t('profileTitle') }}</strong>
          <small>{{ auth.user?.name }} · {{ t('profileHint') }}</small>
        </div>
      </button>
      <button
        v-if="canUseAdminWeb(auth.role)"
        type="button"
        class="sale-row tap-row"
        @click="switchAdmin"
      >
        <strong>Admin Control</strong>
      </button>
      <button type="button" class="sale-row tap-row is-danger" @click="logout">
        <strong>{{ t('logout') }}</strong>
      </button>
    </div>
  </div>
</template>
