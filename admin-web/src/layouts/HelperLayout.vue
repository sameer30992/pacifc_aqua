<script setup>
import { computed, onMounted, onUnmounted, provide, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useTripStore } from '@/stores/trip'
import { useOrdersInboxStore } from '@/stores/ordersInbox'
import { useCustomersStore } from '@/stores/customers'
import { useSyncQueueStore } from '@/stores/syncQueue'
import { useFieldI18n } from '@/helper/i18n'
import { isNativeShell } from '@/utils/appTarget'
import { connectOrderNotifications, disconnectOrderNotifications } from '@/services/stompOrders'
import { startPushNotifications } from '@/services/pushNotifications'
import {
  checkForAppUpdate,
  dismissAppUpdate,
  openAppUpdateDownload,
} from '@/services/appUpdate'
import PaAvatar from '@/components/PaAvatar.vue'
import PersonAvatar from '@/components/PersonAvatar.vue'
import SwipeDismissBanner from '@/components/SwipeDismissBanner.vue'

const isNative = isNativeShell() || document.body.classList.contains('is-native')

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const trip = useTripStore()
const inbox = useOrdersInboxStore()
const customersStore = useCustomersStore()
const sync = useSyncQueueStore()
const { t, lang, toggleLang } = useFieldI18n()

const sheet = ref({
  open: false,
  title: '',
  message: '',
  onConfirm: null,
  onCancel: null,
  force: false,
  confirmLabel: '',
  cancelLabel: '',
})
const toast = ref({
  open: false,
  title: '',
  sub: '',
  kind: 'is-success',
  photo: '',
  name: '',
  address: '',
  products: '',
})
let toastTimer = null
let pollTimer = null
let ordersReady = false

const hideNav = computed(() => !!route.meta.hideNav)
const activeTab = computed(() => route.meta.tab || '')

const greeting = computed(() => t('greeting', { name: auth.user?.name || '' }))

const syncClass = computed(() => {
  const s = sync.status
  if (s === 'pending') return 'is-pending'
  if (s === 'syncing') return 'is-syncing'
  if (s === 'done') return 'is-done'
  return 'is-idle' // CSS hides cloud when nothing pending
})

function dismissGlassToast() {
  clearTimeout(toastTimer)
  toast.value.open = false
}

function onGlassToastClick() {
  if (toast.value.address || toast.value.products || toast.value.name) {
    dismissGlassToast()
    router.push({ name: 'helper-orders' })
  }
}

function showGlassToast(title, sub = '', kind = 'is-success', extra = {}) {
  toast.value = {
    open: true,
    title,
    sub,
    kind,
    photo: extra.photo || '',
    name: extra.name || '',
    address: extra.address || '',
    products: extra.products || '',
  }
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value.open = false
  }, extra.durationMs || (extra.photo || extra.products || extra.address ? 5200 : 3600))
}

function openSheet(title, message, onConfirm, opts = {}) {
  sheet.value = {
    open: true,
    title,
    message,
    onConfirm,
    onCancel: typeof opts.onCancel === 'function' ? opts.onCancel : null,
    force: !!opts.force,
    confirmLabel: opts.confirmLabel || '',
    cancelLabel: opts.cancelLabel || '',
  }
}

function closeSheet() {
  if (sheet.value.force) return
  const cancel = sheet.value.onCancel
  sheet.value.open = false
  if (typeof cancel === 'function') cancel()
}

function confirmSheet() {
  const fn = sheet.value.onConfirm
  const force = sheet.value.force
  if (!force) {
    sheet.value.onCancel = null
    sheet.value.open = false
  }
  if (typeof fn === 'function') fn()
}

function promptAppUpdate(update) {
  if (!update?.apkUrl) return
  const msg = update.releaseNotes
    ? t('updateAvailableNotes', { name: update.versionName, notes: update.releaseNotes })
    : t('updateAvailableMsg', { name: update.versionName })
  openSheet(
    t('updateAvailableTitle'),
    msg,
    () => {
      openAppUpdateDownload(update.apkUrl).catch(() => {})
    },
    {
      force: !!update.forceUpdate,
      confirmLabel: t('updateNow'),
      cancelLabel: t('updateLater'),
      onCancel: update.forceUpdate ? null : () => dismissAppUpdate(update.versionCode),
    },
  )
}

provide('fieldUi', { t, showGlassToast, openSheet, closeSheet, promptAppUpdate })

function goTab(tab) {
  const map = {
    home: 'helper-home',
    visits: 'helper-visits',
    orders: 'helper-orders',
    more: 'helper-more',
  }
  const name = map[tab]
  if (name) router.push({ name })
}

async function retrySync() {
  const r = await sync.flush()
  if (r.ok) showGlassToast(t('syncStatus'), t('syncIdle'), 'is-success')
  else if (r.fail) showGlassToast(t('syncStatus'), sync.lastError || 'Failed', 'is-error')
}

function onFocusRefresh() {
  // Throttled inside store — avoid mine stampede on WebView resume.
  inbox.refresh().catch(() => {})
  if (navigator.onLine) sync.flush()
}

function onOnline() {
  sync.flush()
}

watch(
  () => inbox.unreadCount,
  (n, prev) => {
    if (!ordersReady) return
    if (n > (prev || 0) && inbox.latestUnread) {
      const o = inbox.latestUnread
      const products = (o.lines || [])
        .map((l) => `${l.qty || 1}× ${l.productName || ''}`.trim())
        .filter(Boolean)
        .join(' · ')
      const photo =
        customersStore?.byId?.(o.customerId)?.avatarPath || o.customerAvatarPath || ''
      showGlassToast(t('newOrderToast'), o.customerName || 'Customer', 'is-success', {
        photo,
        name: o.customerName || 'Customer',
        address: o.deliveryAddress || '',
        products,
      })
    }
  },
)

watch(
  () => inbox.lastCancelEvent?.at,
  (at) => {
    if (!ordersReady || !at) return
    const ev = inbox.lastCancelEvent
    if (!ev) return
    showGlassToast(t('orderCancelledToast'), ev.customerName || 'Customer', 'is-error', {
      photo: ev.customerAvatarPath || '',
      name: ev.customerName || 'Customer',
      address: ev.deliveryAddress || '',
    })
  },
)

onMounted(async () => {
  // Single field boot warm-up — child views must not re-fetch these on mount.
  await Promise.all([
    customersStore.ensureLoaded().catch(() => {}),
    trip.refreshFromServer().catch(() => {}),
    inbox.refresh({ force: true }).catch(() => {}),
  ])
  ordersReady = true
  connectOrderNotifications(auth.user?.id)
  startPushNotifications({
    onOpenOrders: () => router.push({ name: 'helper-orders' }),
  })
  pollTimer = setInterval(() => inbox.refresh(), 25000)
  window.addEventListener('focus', onFocusRefresh)
  window.addEventListener('online', onOnline)
  if (navigator.onLine) sync.flush()
  if (isNative) {
    checkForAppUpdate()
      .then((u) => u && promptAppUpdate(u))
      .catch(() => {})
  }
})

onUnmounted(() => {
  disconnectOrderNotifications()
  clearInterval(pollTimer)
  clearTimeout(toastTimer)
  window.removeEventListener('focus', onFocusRefresh)
  window.removeEventListener('online', onOnline)
})

watch(
  () => auth.user?.id,
  (id) => {
    if (id) connectOrderNotifications(id)
  },
)
</script>

<template>
  <div class="field-app phone-shell" :class="{ 'is-native': isNative }">
    <div class="phone-inner" :class="{ 'nav-hidden': hideNav }">
      <header id="phoneHeader" class="phone-header">
        <div class="phone-brand">
          <img
            class="phone-brand-logo"
            src="/assets/brand/pacific-aqua-logo.png"
            alt="Pacific Aqua"
            width="48"
            height="48"
          />
          <div class="phone-brand-text">
            <small>Pacific Aqua</small>
            <strong id="greeting">{{ greeting }}</strong>
          </div>
        </div>
        <div class="header-actions">
          <button
            type="button"
            class="sync-btn"
            :class="syncClass"
            :title="t('syncStatus')"
            :aria-label="t('syncStatus')"
            @click="retrySync"
          >
            <span class="sync-state sync-state-idle" aria-hidden="true">
              <svg class="sync-ico" viewBox="0 0 24 24" fill="none">
                <path
                  d="M7.2 17.2h9.1a3.55 3.55 0 0 0 .55-7.05 4.85 4.85 0 0 0-9.35-1.35A3.35 3.35 0 0 0 7.2 17.2Z"
                  stroke="currentColor"
                  stroke-width="1.85"
                  stroke-linejoin="round"
                />
                <path
                  d="M12 14.6V9.4M12 9.4l-2.15 2.15M12 9.4l2.15 2.15"
                  stroke="currentColor"
                  stroke-width="1.85"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                />
              </svg>
              <span v-if="sync.pendingCount" class="sync-count">{{ sync.pendingCount }}</span>
            </span>
          </button>
          <button type="button" class="lang-btn" @click="toggleLang">{{ t('langBtn') }}</button>
          <button
            type="button"
            class="phone-profile-btn"
            :aria-label="t('profileTitle')"
            @click="router.push({ name: 'helper-profile', query: { from: route.name } })"
          >
            <PaAvatar :name="auth.user?.name" :photo="auth.user?.avatarPath" kind="user" size="md" />
          </button>
        </div>
      </header>

      <div class="phone-body">
        <router-view />
      </div>

      <SwipeDismissBanner
        v-if="toast.open"
        class="glass-toast"
        :class="[toast.kind, { 'is-rich': toast.photo || toast.address || toast.products }]"
        role="status"
        :reset-key="`${toast.title}|${toast.sub}|${toast.kind}`"
        @dismiss="dismissGlassToast"
        @click="onGlassToastClick"
      >
        <PersonAvatar
          v-if="toast.photo || toast.name"
          type="customer"
          :name="toast.name || toast.sub"
          :photo="toast.photo"
          size="lg"
          disabled
        />
        <div class="glass-toast-body">
          <strong>{{ toast.title }}</strong>
          <small v-if="toast.sub">{{ toast.sub }}</small>
          <small v-if="toast.address" class="glass-toast-addr">{{ toast.address }}</small>
          <small v-if="toast.products" class="glass-toast-prods">{{ toast.products }}</small>
        </div>
      </SwipeDismissBanner>

      <div v-if="sheet.open" class="bottom-sheet">
        <div class="bottom-sheet-backdrop" @click="closeSheet" />
        <div class="bottom-sheet-panel" role="dialog" aria-modal="true">
          <div class="bottom-sheet-handle" />
          <h3>{{ sheet.title }}</h3>
          <p style="white-space: pre-wrap">{{ sheet.message }}</p>
          <div class="bottom-sheet-actions">
            <button
              v-if="!sheet.force"
              type="button"
              class="ghost-full"
              @click="closeSheet"
            >
              {{ sheet.cancelLabel || t('cancel') }}
            </button>
            <button type="button" class="full-btn" @click="confirmSheet">
              {{ sheet.confirmLabel || t('continue') }}
            </button>
          </div>
        </div>
      </div>

      <nav v-show="!hideNav" class="phone-nav phone-nav-glass phone-nav-4" aria-label="Field navigation">
        <button type="button" :class="{ active: activeTab === 'home' }" @click="goTab('home')">
          <span class="nav-ico-wrap" aria-hidden="true">
            <span class="nav-ico">
              <svg viewBox="0 0 24 24"><path d="M4 10.5 12 4l8 6.5V20a1 1 0 0 1-1 1h-5v-6H10v6H5a1 1 0 0 1-1-1v-9.5Z" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/></svg>
            </span>
          </span>
          <span class="nav-label">{{ t('home') }}</span>
        </button>
        <button type="button" :class="{ active: activeTab === 'visits' }" @click="goTab('visits')">
          <span class="nav-ico-wrap" aria-hidden="true">
            <span class="nav-ico">
              <svg viewBox="0 0 24 24"><path d="M8 7h11M8 12h11M8 17h8M5 7h.01M5 12h.01M5 17h.01" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>
            </span>
          </span>
          <span class="nav-label">{{ t('myVisits') }}</span>
        </button>
        <button
          type="button"
          :class="{ active: activeTab === 'orders' }"
          :aria-label="inbox.unreadCount ? t('ordersNewCount', { n: inbox.unreadCount }) : t('orders')"
          @click="goTab('orders')"
        >
          <span class="nav-ico-wrap" aria-hidden="true">
            <span class="nav-ico">
              <svg viewBox="0 0 24 24"><path d="M6 8h12l-1 11H7L6 8Zm3-3h6l1 3H8l1-3Z" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/></svg>
            </span>
            <span v-if="inbox.unreadCount" class="nav-dot" title="New orders" />
          </span>
          <span class="nav-label">{{ t('orders') }}</span>
        </button>
        <button type="button" :class="{ active: activeTab === 'more' }" @click="goTab('more')">
          <span class="nav-ico-wrap" aria-hidden="true">
            <span class="nav-ico">
              <svg viewBox="0 0 24 24"><circle cx="6" cy="12" r="1.6"/><circle cx="12" cy="12" r="1.6"/><circle cx="18" cy="12" r="1.6"/></svg>
            </span>
            <span v-if="sync.pendingCount" class="nav-dot is-sync" title="Pending sync" />
          </span>
          <span class="nav-label">{{ t('more') }}</span>
        </button>
      </nav>
    </div>
  </div>
</template>

<style scoped>
.field-app.phone-shell {
  min-height: 100dvh;
  max-height: 100dvh;
  overflow: hidden;
  background:
    radial-gradient(900px 500px at 20% -10%, rgba(124, 108, 240, 0.2), transparent 55%),
    #ebe7f7;
  display: grid;
  place-items: stretch;
}
.phone-inner {
  display: flex;
  flex-direction: column;
  height: 100dvh;
  max-width: 480px;
  width: 100%;
  margin: 0 auto;
  background: #f7f5fc;
  position: relative;
}
.phone-header {
  flex-shrink: 0;
}
.phone-body {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 0.85rem 0.85rem 5.5rem;
}
.phone-inner.nav-hidden .phone-body {
  padding-bottom: 1rem;
}
</style>
