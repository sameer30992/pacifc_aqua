<script setup>
import { computed, onMounted, onUnmounted, provide, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useTripStore } from '@/stores/trip'
import { useOrdersInboxStore } from '@/stores/ordersInbox'
import { useSyncQueueStore } from '@/stores/syncQueue'
import { useFieldI18n } from '@/helper/i18n'
import { connectOrderNotifications, disconnectOrderNotifications } from '@/services/stompOrders'
import PaAvatar from '@/components/PaAvatar.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const trip = useTripStore()
const inbox = useOrdersInboxStore()
const sync = useSyncQueueStore()
const { t, lang, toggleLang } = useFieldI18n()

const sheet = ref({ open: false, title: '', message: '', onConfirm: null })
const toast = ref({ open: false, title: '', sub: '', kind: 'is-success' })
let toastTimer = null
let pollTimer = null

const hideNav = computed(() => !!route.meta.hideNav)
const activeTab = computed(() => route.meta.tab || '')

const greeting = computed(() => t('greeting', { name: auth.user?.name || '' }))

const syncClass = computed(() => {
  const s = sync.status
  if (s === 'pending') return 'is-pending'
  if (s === 'syncing') return 'is-syncing'
  if (s === 'done') return 'is-done'
  return 'is-idle'
})

function showGlassToast(title, sub = '', kind = 'is-success') {
  toast.value = { open: true, title, sub, kind }
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value.open = false
  }, 2400)
}

function openSheet(title, message, onConfirm) {
  sheet.value = { open: true, title, message, onConfirm }
}

function closeSheet() {
  sheet.value.open = false
}

function confirmSheet() {
  const fn = sheet.value.onConfirm
  closeSheet()
  if (typeof fn === 'function') fn()
}

provide('fieldUi', { t, showGlassToast, openSheet, closeSheet })

async function goTab(tab) {
  if (tab === 'new') {
    if (trip.state !== 'loaded') {
      openSheet(t('plantOutTitle'), t('needLoadAlert'), () => router.push({ name: 'helper-plant-out' }))
      return
    }
    router.push({ name: 'helper-visit' })
    return
  }
  const map = {
    home: 'helper-home',
    visits: 'helper-visits',
    orders: 'helper-orders',
    more: 'helper-more',
  }
  router.push({ name: map[tab] })
}

async function retrySync() {
  const r = await sync.flush()
  if (r.ok) showGlassToast(t('syncStatus'), t('syncIdle'), 'is-success')
  else if (r.fail) showGlassToast(t('syncStatus'), sync.lastError || 'Failed', 'is-error')
}

function onFocusRefresh() {
  inbox.refresh()
  if (navigator.onLine) sync.flush()
}

function onOnline() {
  sync.flush()
}

watch(
  () => inbox.unreadCount,
  (n, prev) => {
    if (n > (prev || 0) && inbox.latestUnread) {
      const o = inbox.latestUnread
      showGlassToast(t('newOrderToast'), o.customerName || '', 'is-success')
    }
  },
)

onMounted(async () => {
  await trip.refreshFromServer()
  await inbox.refresh()
  connectOrderNotifications(auth.user?.id)
  pollTimer = setInterval(() => inbox.refresh(), 25000)
  window.addEventListener('focus', onFocusRefresh)
  window.addEventListener('online', onOnline)
  if (navigator.onLine) sync.flush()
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
  <div class="field-app phone-shell">
    <div class="phone-inner" :class="{ 'nav-hidden': hideNav }">
      <header id="phoneHeader" class="phone-header">
        <div class="phone-brand">
          <img src="/assets/brand/pacific-aqua-logo.png" alt="" width="28" height="28" />
          <div>
            <strong>Pacific Aqua</strong>
            <small id="greeting">{{ greeting }}</small>
          </div>
        </div>
        <div class="phone-header-actions">
          <button
            type="button"
            class="sync-pill"
            :class="syncClass"
            :title="t('syncStatus')"
            @click="retrySync"
          >
            <span v-if="sync.pendingCount" class="sync-count">{{ sync.pendingCount }}</span>
            <span class="sync-label">{{
              sync.status === 'syncing' ? '…' : sync.pendingCount ? 'Sync' : 'OK'
            }}</span>
          </button>
          <button type="button" class="lang-chip" @click="toggleLang">{{ t('langBtn') }}</button>
          <PaAvatar :name="auth.user?.name" :src="auth.user?.avatarPath" size="sm" />
        </div>
      </header>

      <div class="phone-body">
        <router-view />
      </div>

      <div v-if="toast.open" class="glass-toast" :class="toast.kind">
        <strong>{{ toast.title }}</strong>
        <small v-if="toast.sub">{{ toast.sub }}</small>
      </div>

      <div v-if="sheet.open" class="bottom-sheet" @click.self="closeSheet">
        <div class="bottom-sheet-panel" role="dialog" aria-modal="true">
          <div class="bottom-sheet-handle" />
          <h3>{{ sheet.title }}</h3>
          <p>{{ sheet.message }}</p>
          <div class="bottom-sheet-actions">
            <button type="button" class="btn btn-ghost" @click="closeSheet">{{ t('cancel') }}</button>
            <button type="button" class="btn btn-primary" @click="confirmSheet">{{ t('continue') }}</button>
          </div>
        </div>
      </div>

      <nav v-show="!hideNav" class="phone-nav phone-nav-glass phone-nav-5" aria-label="Field navigation">
        <button type="button" :class="{ active: activeTab === 'home' }" @click="goTab('home')">
          <span class="nav-ico" aria-hidden="true">
            <svg viewBox="0 0 24 24"><path d="M4 10.5 12 4l8 6.5V20a1 1 0 0 1-1 1h-5v-6H10v6H5a1 1 0 0 1-1-1v-9.5Z" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/></svg>
          </span>
          <span class="nav-label">{{ t('home') }}</span>
          <span v-if="inbox.unreadCount || sync.pendingCount" class="nav-dot" />
        </button>
        <button type="button" :class="{ active: activeTab === 'new' }" @click="goTab('new')">
          <span class="nav-ico" aria-hidden="true">
            <svg viewBox="0 0 24 24"><path d="M12 5v14M5 12h14" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>
          </span>
          <span class="nav-label">{{ t('visitNav') }}</span>
          <span v-if="trip.state === 'none'" class="nav-dot" />
        </button>
        <button type="button" :class="{ active: activeTab === 'visits' }" @click="goTab('visits')">
          <span class="nav-ico" aria-hidden="true">
            <svg viewBox="0 0 24 24"><path d="M8 7h11M8 12h11M8 17h8M5 7h.01M5 12h.01M5 17h.01" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>
          </span>
          <span class="nav-label">{{ t('myVisits') }}</span>
          <span v-if="sync.pendingCount" class="nav-dot" />
        </button>
        <button type="button" :class="{ active: activeTab === 'orders' }" @click="goTab('orders')">
          <span class="nav-ico" aria-hidden="true">
            <svg viewBox="0 0 24 24"><path d="M6 8h12l-1 11H7L6 8Zm3-3h6l1 3H8l1-3Z" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/></svg>
          </span>
          <span class="nav-label">{{ t('orders') }}</span>
          <span v-if="inbox.unreadCount" class="nav-dot" />
        </button>
        <button type="button" :class="{ active: activeTab === 'more' }" @click="goTab('more')">
          <span class="nav-ico" aria-hidden="true">
            <svg viewBox="0 0 24 24"><circle cx="6" cy="12" r="1.6"/><circle cx="12" cy="12" r="1.6"/><circle cx="18" cy="12" r="1.6"/></svg>
          </span>
          <span class="nav-label">{{ t('more') }}</span>
          <span v-if="sync.pendingCount" class="nav-dot" />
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
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
  padding: 0.65rem 0.85rem;
  border-bottom: 1px solid rgba(124, 108, 240, 0.12);
  background: rgba(255, 255, 255, 0.82);
  backdrop-filter: blur(12px);
}
.phone-brand {
  display: flex;
  align-items: center;
  gap: 0.55rem;
  min-width: 0;
}
.phone-brand strong {
  display: block;
  font-size: 0.88rem;
  line-height: 1.1;
}
.phone-brand small {
  display: block;
  color: var(--muted, #6b6280);
  font-size: 0.72rem;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 11rem;
}
.phone-header-actions {
  display: flex;
  align-items: center;
  gap: 0.35rem;
}
.sync-pill {
  border: 1px solid rgba(124, 108, 240, 0.2);
  border-radius: 999px;
  background: #fff;
  padding: 0.25rem 0.55rem;
  font-size: 0.68rem;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  gap: 0.25rem;
  cursor: pointer;
}
.sync-pill.is-pending {
  color: #b45309;
  border-color: rgba(180, 83, 9, 0.35);
}
.sync-pill.is-syncing {
  color: var(--primary, #7c6cf0);
}
.lang-chip {
  border: 1px solid rgba(124, 108, 240, 0.2);
  border-radius: 999px;
  background: #fff;
  padding: 0.25rem 0.5rem;
  font-size: 0.68rem;
  font-weight: 700;
  cursor: pointer;
}
.phone-body {
  flex: 1;
  overflow: auto;
  padding: 0.75rem 0.85rem 5.5rem;
}
.phone-inner.nav-hidden .phone-body {
  padding-bottom: 1rem;
}
.glass-toast {
  position: absolute;
  left: 0.85rem;
  right: 0.85rem;
  bottom: 5.2rem;
  z-index: 30;
  padding: 0.7rem 0.85rem;
  border-radius: 0.85rem;
  background: rgba(255, 255, 255, 0.92);
  border: 1px solid rgba(124, 108, 240, 0.18);
  box-shadow: 0 12px 30px rgba(15, 23, 42, 0.12);
  display: grid;
  gap: 0.15rem;
}
.phone-inner.nav-hidden .glass-toast {
  bottom: 1rem;
}
.glass-toast.is-success strong {
  color: #047857;
}
.glass-toast.is-error strong {
  color: #be123c;
}
.glass-toast small {
  color: var(--muted, #6b6280);
  font-weight: 600;
}
.bottom-sheet {
  position: absolute;
  inset: 0;
  z-index: 40;
  background: rgba(45, 30, 90, 0.35);
  display: grid;
  align-items: end;
}
.bottom-sheet-panel {
  background: #fff;
  border-radius: 1.1rem 1.1rem 0 0;
  padding: 0.75rem 1rem 1.1rem;
}
.bottom-sheet-handle {
  width: 2.5rem;
  height: 0.28rem;
  border-radius: 999px;
  background: #d4d0e4;
  margin: 0.15rem auto 0.75rem;
}
.bottom-sheet-actions {
  display: flex;
  gap: 0.5rem;
  justify-content: flex-end;
  margin-top: 0.85rem;
}
</style>
