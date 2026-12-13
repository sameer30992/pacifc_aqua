<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { inject } from 'vue'
import http from '@/api/http'
import { useTripStore } from '@/stores/trip'
import { useOrdersInboxStore } from '@/stores/ordersInbox'
import { useAuthStore } from '@/stores/auth'
import { useCustomersStore } from '@/stores/customers'
import PersonAvatar from '@/components/PersonAvatar.vue'
import ProductQtyPills from '@/components/ProductQtyPills.vue'
import FieldSkeleton from '@/components/FieldSkeleton.vue'
import SwipeDismissBanner from '@/components/SwipeDismissBanner.vue'
import { onProductIconError, productIcon } from '@/utils/productIcon'

const router = useRouter()
const trip = useTripStore()
const inbox = useOrdersInboxStore()
const auth = useAuthStore()
const customersStore = useCustomersStore()
const { t } = inject('fieldUi')

const stats = ref({ visits: 0, empties: 0 })
const recent = ref([])
const tripCount = ref(0)
const tripStartedAt = ref(null)
const showStockSheet = ref(false)
const showQueueSheet = ref(false)
const homeLoading = ref(true)
const queueLoading = ref(false)
const queueStops = ref([])
/** customerId → today’s open order (for deliveryAddress / mapLink) */
const orderByCustomer = ref({})
const productById = reactive({})

const todayLabel = computed(() =>
  new Intl.DateTimeFormat('en-IN', {
    timeZone: 'Asia/Kolkata',
    weekday: 'short',
    day: 'numeric',
    month: 'short',
  }).format(new Date()),
)

const tripTimeLabel = computed(() => {
  // Only an open (loaded) trip has a "Started" time — not after close / before next load
  if (trip.state !== 'loaded' || !tripStartedAt.value) return '—'
  return new Intl.DateTimeFormat('en-IN', {
    timeZone: 'Asia/Kolkata',
    hour: 'numeric',
    minute: '2-digit',
  }).format(new Date(tripStartedAt.value))
})

const statusLabel = computed(() => {
  if (trip.state === 'loaded') return t('tripOnRoute')
  if (trip.state === 'closed') return t('tripClosed')
  return t('tripNeedLoad')
})

const tripBtnLabel = computed(() => {
  if (trip.state === 'loaded') return t('tripReturnBtn')
  if (trip.state === 'closed') return t('tripNewBtn')
  return t('tripLoadBtn')
})

const primaryLabel = computed(() =>
  trip.state === 'loaded' ? t('newVisit') : t('homeLoadCta'),
)

function inr(n) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(n || 0)
}

function todayKey() {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date())
}

function stockIcon(item) {
  return productIcon(productById[item.productId] || item)
}

function visitOnTrip(v, startMs) {
  if (!startMs) return false
  const at = v.visitAt ? new Date(v.visitAt).getTime() : 0
  return at >= startMs - 60_000
}

function visitWhenLabel(v) {
  if (!v?.visitAt) return '—'
  return new Intl.DateTimeFormat('en-IN', {
    timeZone: 'Asia/Kolkata',
    day: 'numeric',
    month: 'short',
    hour: 'numeric',
    minute: '2-digit',
  }).format(new Date(v.visitAt))
}

function visitMeta(v) {
  const parts = [v.visitNo]
  if (v.tripId) parts.push(t('visitMetaTrip', { n: v.tripId }))
  parts.push(visitWhenLabel(v))
  return parts.join(' · ')
}

/** Money hint: Due = balance left; Paid = cleared; no PENDING jargon. */
function visitMoneyHint(v) {
  const bal = Number(v.balance || 0)
  const total = Number(v.amountTotal || 0)
  if (bal > 0) return { text: t('visitDue', { amount: inr(bal) }), cls: 'is-due' }
  if (total > 0) return { text: t('visitPaid'), cls: 'is-paid' }
  return { text: t('visitNoBill'), cls: 'is-mute' }
}

async function loadHome() {
  homeLoading.value = true
  try {
  // Trip/customers/orders are warmed by HelperLayout — only home-specific data here.
  try {
    const { data } = await http.get('/products', { params: { activeOnly: true } })
    Object.keys(productById).forEach((k) => delete productById[k])
    ;(data || []).forEach((p) => {
      productById[p.id] = p
    })
  } catch {
    /* icons fall back by name */
  }
  try {
    const day = todayKey()
    const { data } = await http.get('/plant-trips', { params: { from: day, to: day } })
    const mine = (Array.isArray(data) ? data : [])
      .filter((row) => row.helperId === auth.user?.id)
      .sort((a, b) => new Date(b.startedAt || 0) - new Date(a.startedAt || 0))
    tripCount.value = mine.length
    const open = mine.find((row) => row.status === 'LOADED')
    tripStartedAt.value =
      trip.state === 'loaded' ? open?.startedAt || trip.startedAt || null : null
  } catch {
    tripCount.value = trip.state === 'none' ? 0 : 1
    tripStartedAt.value = trip.state === 'loaded' ? trip.startedAt || null : null
  }
  try {
    const from = todayKey()
    const { data } = await http.get('/visits', { params: { from, to: from, page: 0, size: 20 } })
    const items = data?.content || data?.items || []
    stats.value.visits = items.length
    stats.value.empties = items.reduce(
      (s, v) => s + (v.lines || []).reduce((a, l) => a + Number(l.qtyMila || 0), 0),
      0,
    )
    // Recent list + trip cash/empties = open trip only
    const startMs = trip.state === 'loaded' && tripStartedAt.value
      ? new Date(tripStartedAt.value).getTime()
      : null
    const onThisTrip = startMs ? items.filter((v) => visitOnTrip(v, startMs)) : []
    recent.value = onThisTrip.slice(0, 8)
    if (trip.state === 'loaded' && startMs) {
      trip.cashInHand = onThisTrip.reduce((s, v) => s + Number(v.amountPaid || 0), 0)
      trip.emptiesInVan = onThisTrip.reduce(
        (s, v) => s + (v.lines || []).reduce((a, l) => a + Number(l.qtyMila || 0), 0),
        0,
      )
    }
  } catch {
    /* ignore */
  }
  } finally {
    homeLoading.value = false
  }
}

function tripAction() {
  if (trip.state === 'loaded') router.push({ name: 'helper-plant-in' })
  else if (trip.state === 'closed') {
    trip.startNewTrip()
    router.push({ name: 'helper-plant-out' })
  } else router.push({ name: 'helper-plant-out' })
}

function primaryAction() {
  if (trip.state === 'loaded') router.push({ name: 'helper-visit' })
  else router.push({ name: 'helper-plant-out' })
}

function stopProducts(stop) {
  const lines = stop?.mergedForDate?.length ? stop.mergedForDate : stop?.standingDaily || []
  return (lines || []).filter((l) => Number(l.qty) > 0)
}

function stopCustomer(stop) {
  const c = customersStore.byId(stop.customerId)
  return {
    name: c?.name || stop.customerName || 'Customer',
    photo: c?.avatarPath || stop.customerAvatarPath || '',
    phone: c?.phone || stop.customerPhone || '',
    address: c?.cityArea || stop.customerArea || '',
    cardNo: c?.cardNo || stop.customerCardNo || '',
    balance: c?.outstanding,
  }
}

function stopOrder(stop) {
  return orderByCustomer.value[Number(stop.customerId)] || null
}

/** Order delivery address from admin, else customer default area. */
function stopAddress(stop) {
  const order = stopOrder(stop)
  const fromOrder = String(order?.deliveryAddress || '').trim()
  if (fromOrder) return fromOrder
  return stopCustomer(stop).address || stop.customerArea || ''
}

function stopMapHref(stop) {
  const order = stopOrder(stop)
  const link = String(order?.mapLink || '').trim()
  if (link) return link
  const addr = stopAddress(stop)
  if (!addr) return ''
  return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(addr)}`
}

function formatPhone(phone) {
  const raw = String(phone || '').replace(/\D/g, '')
  if (raw.length === 10) return `${raw.slice(0, 5)} ${raw.slice(5)}`
  return String(phone || '').trim()
}

function telHref(phone) {
  const digits = String(phone || '').replace(/\D/g, '')
  return digits ? `tel:${digits}` : ''
}

function productThumb(line) {
  return productIcon(productById[line.productId] || line)
}

const queuePending = computed(() => queueStops.value.filter((s) => !s.visitedToday))
const queueDone = computed(() => queueStops.value.filter((s) => s.visitedToday))

async function openQueueSheet() {
  if (trip.state !== 'loaded' || !trip.rollingId) return
  showQueueSheet.value = true
  queueLoading.value = true
  try {
    const { data } = await http.get(`/rollings/${trip.rollingId}`)
    queueStops.value = Array.isArray(data?.stops) ? data.stops : []
    // Prefer already-warmed inbox; force refresh only if empty.
    if (!inbox.orders?.length) {
      await inbox.refresh().catch(() => {})
    }
    const byCustomer = {}
    for (const o of inbox.orders || []) {
      const id = Number(o.customerId)
      if (!id) continue
      const prev = byCustomer[id]
      const score = (x) => (x?.mapLink ? 2 : 0) + (x?.deliveryAddress ? 1 : 0)
      if (!prev || score(o) >= score(prev)) byCustomer[id] = o
    }
    orderByCustomer.value = byCustomer
  } catch {
    queueStops.value = []
    orderByCustomer.value = {}
  } finally {
    queueLoading.value = false
  }
}

function closeQueueSheet() {
  showQueueSheet.value = false
}

onMounted(async () => {
  await loadHome()
})
</script>

<template>
  <div class="screen active helper-home">
    <p class="home-day">{{ todayLabel }}</p>

    <template v-if="homeLoading">
      <FieldSkeleton variant="trip" />
      <FieldSkeleton variant="stats" />
      <div class="sticky-cta" style="margin-top: 0.55rem">
        <span class="fa-skel-bar fa-skel-w-100 fa-skel-h-lg" style="height: 2.75rem; border-radius: 0.85rem" aria-hidden="true" />
      </div>
      <div class="list-card" style="margin-top: 0.75rem">
        <div class="list-card-head"><span>{{ t('recentVisits') }}</span></div>
        <FieldSkeleton variant="visit-row" :count="4" />
      </div>
    </template>

    <template v-else>
    <article class="trip-card">
      <div class="trip-top">
        <div class="trip-title">
          <small>{{ trip.rollingName || t('todayTrip') }}</small>
          <strong id="tripStatusLabel">{{ statusLabel }}</strong>
          <div class="trip-meta">
            <div>
              <span>{{ t('tripMetaTrips') }}</span>
              <strong>{{ tripCount }}</strong>
            </div>
            <div>
              <span>{{ t('tripMetaStarted') }}</span>
              <strong>{{ tripTimeLabel }}</strong>
            </div>
          </div>
        </div>
        <button type="button" class="btn-mini" @click="tripAction">{{ tripBtnLabel }}</button>
      </div>
      <p v-if="trip.lockHeldByOther" class="muted" style="margin: 0.35rem 0 0; font-size: 0.78rem">
        {{ trip.lockUserName || 'Partner' }} is editing van load
      </p>
      <button
        v-if="trip.nextStop && trip.state === 'loaded'"
        type="button"
        class="trip-next"
        @click="openQueueSheet"
      >
        <span class="trip-next-text">
          <template v-if="trip.nextStop.customerId">
            <PersonAvatar
              type="customer"
              :name="trip.nextStop.customerName"
              :photo="customersStore.byId(trip.nextStop.customerId)?.avatarPath || trip.nextStop.customerAvatarPath"
              size="xs"
              disabled
            />
            <span>
              Next · {{ trip.nextStop.customerName }}
              · {{ trip.nextStop.remainingStops }}/{{ trip.nextStop.totalStops }} left
            </span>
          </template>
          <template v-else>
            Queue done · {{ trip.nextStop.totalStops || 0 }} stops
          </template>
        </span>
        <span class="trip-next-chevron" aria-hidden="true">›</span>
      </button>
      <div class="trip-steps" aria-label="Trip steps">
        <button
          type="button"
          class="trip-step"
          :class="{
            active: trip.state === 'none',
            done: trip.state === 'loaded' || trip.state === 'closed',
          }"
          @click="tripAction"
        >
          <span class="trip-step-ico" aria-hidden="true">
            <!-- Lucide factory (ISC) — industrial plant -->
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round">
              <path d="M2 20a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V8l-7 5V8l-7 5V4a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z"/>
              <path d="M17 18h1"/>
              <path d="M12 18h1"/>
              <path d="M7 18h1"/>
            </svg>
          </span>
          <small>{{ t('stepLoad') }}</small>
        </button>
        <span
          class="trip-step-line"
          :class="{
            'is-on': trip.state === 'loaded' || trip.state === 'closed',
            'is-done': trip.state === 'closed',
          }"
          aria-hidden="true"
        />
        <button
          type="button"
          class="trip-step"
          :class="{
            active: trip.state === 'loaded',
            done: trip.state === 'closed',
          }"
          :disabled="trip.state === 'none'"
          @click="primaryAction"
        >
          <span class="trip-step-ico" aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none">
              <path d="M3 15.2V8.5h10.2v6.7" stroke="currentColor" stroke-width="1.85" stroke-linejoin="round"/>
              <path d="M13.2 11.2h4.1l2.7 3.1v3.4H13.2v-6.5Z" stroke="currentColor" stroke-width="1.85" stroke-linejoin="round"/>
              <circle cx="7.2" cy="17.6" r="1.55" stroke="currentColor" stroke-width="1.7"/>
              <circle cx="16.6" cy="17.6" r="1.55" stroke="currentColor" stroke-width="1.7"/>
            </svg>
          </span>
          <small>{{ t('stepDeliver') }}</small>
        </button>
        <span
          class="trip-step-line"
          :class="{
            'is-on': trip.state === 'closed',
            'is-done': trip.state === 'closed',
          }"
          aria-hidden="true"
        />
        <button
          type="button"
          class="trip-step"
          :class="{ done: trip.state === 'closed' }"
          :disabled="trip.state !== 'loaded' && trip.state !== 'closed'"
          @click="router.push({ name: 'helper-plant-in' })"
        >
          <span class="trip-step-ico" aria-hidden="true">
            <!-- Lucide factory (ISC) — return to plant -->
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round">
              <path d="M2 20a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V8l-7 5V8l-7 5V4a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z"/>
              <path d="M17 18h1"/>
              <path d="M12 18h1"/>
              <path d="M7 18h1"/>
            </svg>
          </span>
          <small>{{ t('stepReturn') }}</small>
        </button>
      </div>
      <div class="van-stock">
        <div>
          <span>{{ t('vanEmpty') }}</span>
          <strong>{{ trip.emptiesInVan }}</strong>
        </div>
        <button type="button" class="van-stock-tap" @click="showStockSheet = true">
          <span>{{ t('stockLeft') }}</span>
          <strong>{{ trip.stockLeftTotal }}</strong>
        </button>
      </div>
    </article>

    <div class="stats">
      <div class="stat"><span>{{ t('visits') }}</span><strong>{{ stats.visits }}</strong></div>
      <div class="stat"><span>{{ t('empties') }}</span><strong>{{ stats.empties }}</strong></div>
    </div>

    <div class="sticky-cta" style="margin-top: 0.55rem">
      <button type="button" class="full-btn" style="margin-top: 0" @click="primaryAction">{{ primaryLabel }}</button>
    </div>

    <SwipeDismissBanner
      v-if="inbox.latestUnread"
      class="home-order-toast"
      :reset-key="inbox.latestUnread.id"
      @dismiss="inbox.markSeenId(inbox.latestUnread.id)"
      @click="router.push({ name: 'helper-orders' })"
    >
      <PersonAvatar
        type="customer"
        :name="inbox.latestUnread.customerName || 'Customer'"
        :photo="customersStore.byId(inbox.latestUnread.customerId)?.avatarPath || inbox.latestUnread.customerAvatarPath"
        size="md"
        disabled
      />
      <div class="home-order-toast-body">
        <strong>{{ t('newOrderToast') }}</strong>
        <small class="home-order-toast-name">{{ inbox.latestUnread.customerName || 'Customer' }}</small>
        <small
          v-if="inbox.latestUnread.deliveryAddress"
          class="home-order-toast-addr"
        >{{ inbox.latestUnread.deliveryAddress }}</small>
        <small
          v-if="(inbox.latestUnread.lines || []).length"
          class="home-order-toast-prods"
        >{{
          (inbox.latestUnread.lines || [])
            .map((l) => `${l.qty || 1}× ${l.productName || ''}`.trim())
            .filter(Boolean)
            .join(' · ')
        }}</small>
      </div>
      <button type="button" class="btn-mini" @click.stop="router.push({ name: 'helper-orders' })">{{ t('viewOrder') }}</button>
    </SwipeDismissBanner>

    <div class="list-card">
      <div class="list-card-head"><span>{{ t('recentVisits') }}</span></div>
      <button
        v-for="v in recent"
        :key="v.id"
        type="button"
        class="sale-row tap-row home-visit-row"
        @click="router.push({ name: 'helper-visit-detail', params: { id: v.id } })"
      >
        <div class="home-visit-top">
          <div class="home-visit-who">
            <PersonAvatar
              type="customer"
              :name="v.customerName"
              :photo="customersStore.byId(v.customerId)?.avatarPath || v.customerAvatarPath"
              :phone="customersStore.byId(v.customerId)?.phone || v.customerPhone"
              :address="customersStore.byId(v.customerId)?.cityArea || v.customerArea"
              :card-no="customersStore.byId(v.customerId)?.cardNo || v.customerCardNo"
              :balance="customersStore.byId(v.customerId)?.outstanding"
              size="sm"
            />
            <strong>{{ v.customerName }}</strong>
          </div>
          <div class="home-visit-amt">
            <strong>{{ inr(v.amountTotal) }}</strong>
            <small :class="visitMoneyHint(v).cls">{{ visitMoneyHint(v).text }}</small>
          </div>
        </div>
        <div class="home-visit-prods">
          <ProductQtyPills :visit="v" :products="productById" />
        </div>
        <small class="home-visit-when">{{ visitMeta(v) }}</small>
      </button>
      <p v-if="!recent.length" class="muted" style="padding: 0.75rem; text-align: center">
        {{ t('recentVisitsEmpty') }}
      </p>
    </div>
    </template>

    <div v-if="showStockSheet" class="field-picker-sheet" @click.self="showStockSheet = false">
      <div class="field-picker-panel stock-left-panel" role="dialog" aria-modal="true" :aria-label="t('stockLeftDetail')">
        <div class="bottom-sheet-handle" />
        <div class="prod-picker-head">
          <p class="prod-picker-label">{{ t('stockLeftDetail') }}</p>
          <span class="prod-picker-count">{{ trip.stockLeftTotal }}</span>
        </div>
        <div class="stock-left-list">
          <div v-for="item in trip.vanLeftItems" :key="item.key" class="stock-left-row">
            <img class="mobile-prod-icon" :src="stockIcon(item)" alt="" @error="onProductIconError" />
            <span>{{ item.productName || item.label }}</span>
            <strong>{{ item.qty }}</strong>
          </div>
          <p v-if="!trip.vanLeftItems.length" class="muted stock-left-empty">{{ t('noStockLeft') }}</p>
        </div>
        <div class="prod-picker-actions">
          <button type="button" class="btn btn-primary sheet-done-btn" @click="showStockSheet = false">{{ t('done') }}</button>
        </div>
      </div>
    </div>

    <div v-if="showQueueSheet" class="field-picker-sheet" @click.self="closeQueueSheet">
      <div
        class="field-picker-panel queue-sheet-panel"
        role="dialog"
        aria-modal="true"
        :aria-label="t('queueTitle')"
      >
        <div class="bottom-sheet-handle" />
        <div class="prod-picker-head">
          <p class="prod-picker-label">{{ t('queueTitle') }}</p>
          <span class="prod-picker-count">
            {{ queuePending.length }}/{{ queueStops.length || trip.nextStop?.totalStops || 0 }}
          </span>
        </div>
        <div v-if="queueLoading" class="queue-sheet-list" aria-busy="true">
          <FieldSkeleton variant="queue-row" :count="4" />
        </div>
        <div v-else class="queue-sheet-list">
          <article
            v-for="(stop, idx) in queuePending"
            :key="stop.id || stop.customerId"
            class="queue-sheet-row"
            :class="{ 'is-next': idx === 0 }"
          >
            <div class="queue-sheet-top">
              <PersonAvatar
                type="customer"
                :name="stopCustomer(stop).name"
                :photo="stopCustomer(stop).photo"
                :phone="stopCustomer(stop).phone"
                :address="stopAddress(stop)"
                :card-no="stopCustomer(stop).cardNo"
                :balance="stopCustomer(stop).balance"
                size="lg"
              />
              <div class="queue-sheet-body">
                <div class="queue-sheet-name-row">
                  <strong>{{ stopCustomer(stop).name }}</strong>
                  <span v-if="idx === 0" class="queue-sheet-badge">{{ t('queueNext') }}</span>
                </div>
                <p v-if="stopAddress(stop)" class="queue-sheet-address">{{ stopAddress(stop) }}</p>
                <div class="queue-sheet-actions">
                  <a
                    v-if="telHref(stopCustomer(stop).phone)"
                    class="queue-sheet-call"
                    :href="telHref(stopCustomer(stop).phone)"
                    @click.stop
                  >
                    <svg viewBox="0 0 24 24" aria-hidden="true">
                      <path
                        fill="none"
                        stroke="currentColor"
                        stroke-width="1.9"
                        stroke-linecap="round"
                        stroke-linejoin="round"
                        d="M6.6 3.8h2.3l1.1 3.2-1.5 1.5a13.2 13.2 0 0 0 5.5 5.5l1.5-1.5 3.2 1.1v2.3a1.7 1.7 0 0 1-1.7 1.7A15.2 15.2 0 0 1 4.9 5.5 1.7 1.7 0 0 1 6.6 3.8Z"
                      />
                    </svg>
                    {{ formatPhone(stopCustomer(stop).phone) }}
                  </a>
                  <a
                    v-if="stopMapHref(stop)"
                    class="queue-sheet-map"
                    :href="stopMapHref(stop)"
                    target="_blank"
                    rel="noopener noreferrer"
                    @click.stop
                  >
                    <svg viewBox="0 0 24 24" aria-hidden="true">
                      <path
                        fill="none"
                        stroke="currentColor"
                        stroke-width="1.9"
                        stroke-linecap="round"
                        stroke-linejoin="round"
                        d="M12 21s6-5.2 6-10a6 6 0 1 0-12 0c0 4.8 6 10 6 10Z"
                      />
                      <circle cx="12" cy="11" r="2.2" fill="none" stroke="currentColor" stroke-width="1.9" />
                    </svg>
                    {{ t('orderOpenMaps') }}
                  </a>
                </div>
                <div class="queue-sheet-prods">
                  <span
                    v-for="line in stopProducts(stop)"
                    :key="`${stop.id}-${line.productId}`"
                    class="prod-cell"
                    :title="line.productName"
                  >
                    <img :src="productThumb(line)" :alt="line.productName || ''" @error="onProductIconError" />
                    <b>×{{ line.qty }}</b>
                  </span>
                  <span v-if="!stopProducts(stop).length" class="muted">{{ t('queueNoProducts') }}</span>
                </div>
              </div>
              <span class="queue-sheet-num">{{ idx + 1 }}</span>
            </div>
          </article>
          <p v-if="!queuePending.length" class="muted queue-sheet-status">{{ t('queueAllDone') }}</p>
          <template v-if="queueDone.length">
            <p class="queue-sheet-section">{{ t('queueDone') }} · {{ queueDone.length }}</p>
            <article
              v-for="stop in queueDone"
              :key="`done-${stop.id || stop.customerId}`"
              class="queue-sheet-row is-done"
            >
              <div class="queue-sheet-top">
                <PersonAvatar
                  type="customer"
                  :name="stopCustomer(stop).name"
                  :photo="stopCustomer(stop).photo"
                  size="lg"
                />
                <div class="queue-sheet-body">
                  <strong>{{ stopCustomer(stop).name }}</strong>
                  <div class="queue-sheet-prods">
                    <span
                      v-for="line in stopProducts(stop)"
                      :key="`done-${stop.id}-${line.productId}`"
                      class="prod-cell"
                      :title="line.productName"
                    >
                      <img :src="productThumb(line)" :alt="line.productName || ''" @error="onProductIconError" />
                      <b>×{{ line.qty }}</b>
                    </span>
                  </div>
                </div>
                <span class="queue-sheet-num" aria-hidden="true">✓</span>
              </div>
            </article>
          </template>
        </div>
        <div class="prod-picker-actions">
          <button type="button" class="btn btn-primary sheet-done-btn" @click="closeQueueSheet">{{ t('done') }}</button>
        </div>
      </div>
    </div>
  </div>
</template>
