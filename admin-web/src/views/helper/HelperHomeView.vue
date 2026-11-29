<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { inject } from 'vue'
import http from '@/api/http'
import { useTripStore } from '@/stores/trip'
import { useOrdersInboxStore } from '@/stores/ordersInbox'
import { useAuthStore } from '@/stores/auth'
import PaAvatar from '@/components/PaAvatar.vue'
import { productIcon } from '@/utils/productIcon'

const router = useRouter()
const trip = useTripStore()
const inbox = useOrdersInboxStore()
const auth = useAuthStore()
const { t } = inject('fieldUi')

const stats = ref({ visits: 0, collected: 0, pending: 0, empties: 0 })
const recent = ref([])
const tripCount = ref(0)
const tripStartedAt = ref(null)
const showStockSheet = ref(false)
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

function visitLineIcon(l) {
  return productIcon(productById[l.productId] || { name: l.productName, imagePath: l.imagePath })
}

/** Icon pills: given (×n) and empty returns (↓n) both shown when present. */
function visitProductCells(v) {
  const cells = []
  for (const l of v.lines || []) {
    const given = Number(l.qtyDiya || 0)
    const empty = Number(l.qtyMila || 0)
    const name = l.productName || 'Product'
    const icon = visitLineIcon(l)
    if (given > 0) {
      cells.push({
        key: `g-${v.id}-${l.productId}`,
        name,
        label: `×${given}`,
        kind: 'given',
        icon,
      })
    }
    if (empty > 0) {
      cells.push({
        key: `e-${v.id}-${l.productId}`,
        name: `${name} · ${t('visitEmptyShort')}`,
        label: `↓${empty}`,
        kind: 'empty',
        icon,
      })
    }
  }
  return cells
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

/** Money hint: Due = balance left; Paid = cleared; no PENDING jargon. */
function visitMoneyHint(v) {
  const bal = Number(v.balance || 0)
  const total = Number(v.amountTotal || 0)
  if (bal > 0) return { text: t('visitDue', { amount: inr(bal) }), cls: 'is-due' }
  if (total > 0) return { text: t('visitPaid'), cls: 'is-paid' }
  return { text: t('visitNoBill'), cls: 'is-mute' }
}

async function loadHome() {
  await trip.refreshFromServer()
  await inbox.refresh()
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
    const { data } = await http.get('/visits', { params: { from, to: from, page: 0, size: 100 } })
    const items = data?.content || data?.items || []
    stats.value.visits = items.length
    stats.value.collected = items.reduce((s, v) => s + Number(v.amountPaid || 0), 0)
    stats.value.pending = items.reduce((s, v) => s + Number(v.balance || 0), 0)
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

onMounted(loadHome)
</script>

<template>
  <div class="screen active helper-home">
    <p class="home-day">{{ todayLabel }}</p>
    <article class="trip-card">
      <div class="trip-top">
        <div class="trip-title">
          <small>{{ t('todayTrip') }}</small>
          <strong id="tripStatusLabel">{{ statusLabel }}</strong>
        </div>
        <button type="button" class="btn-mini" @click="tripAction">{{ tripBtnLabel }}</button>
      </div>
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
      <div class="trip-meta">
        <div><span>{{ t('tripMetaTrips') }}</span><strong>{{ tripCount }}</strong></div>
        <div><span>{{ t('tripMetaStarted') }}</span><strong>{{ tripTimeLabel }}</strong></div>
      </div>
      <div class="van-stock">
        <div>
          <span>{{ t('vanCash') }}</span>
          <strong>{{ inr(trip.cashInHand) }}</strong>
        </div>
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
      <div class="stat"><span>{{ t('collected') }}</span><strong>{{ inr(stats.collected) }}</strong></div>
      <div class="stat"><span>{{ t('pending') }}</span><strong>{{ inr(stats.pending) }}</strong></div>
      <div class="stat"><span>{{ t('empties') }}</span><strong>{{ stats.empties }}</strong></div>
    </div>

    <div class="sticky-cta" style="margin-top: 0.55rem">
      <button type="button" class="full-btn" style="margin-top: 0" @click="primaryAction">{{ primaryLabel }}</button>
    </div>

    <div v-if="inbox.latestUnread" class="home-order-toast">
      <div class="home-order-toast-ico" aria-hidden="true">
        <svg viewBox="0 0 24 24"><path d="M12 3a5.2 5.2 0 0 0-5.2 5.2v2.1c0 .7-.2 1.4-.6 2L5 14.4h14l-1.2-2.1c-.4-.6-.6-1.3-.6-2V8.2A5.2 5.2 0 0 0 12 3Z" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linejoin="round"/><path d="M9.6 17.2a2.4 2.4 0 0 0 4.8 0" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round"/></svg>
      </div>
      <div class="home-order-toast-body">
        <strong>{{ t('newOrderToast') }}</strong>
        <small>{{ inbox.latestUnread.customerName || 'Customer' }} · {{ inbox.latestUnread.priority || 'NORMAL' }}</small>
      </div>
      <button type="button" class="btn-mini" @click="router.push({ name: 'helper-orders' })">{{ t('viewOrder') }}</button>
    </div>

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
            <PaAvatar :name="v.customerName" size="sm" />
            <strong>{{ v.customerName }}</strong>
          </div>
          <div class="home-visit-amt">
            <strong>{{ inr(v.amountTotal) }}</strong>
            <small :class="visitMoneyHint(v).cls">{{ visitMoneyHint(v).text }}</small>
          </div>
        </div>
        <div class="home-visit-prods" role="list">
          <span
            v-for="cell in visitProductCells(v)"
            :key="cell.key"
            class="prod-cell"
            :class="{ 'is-empty': cell.kind === 'empty' }"
            role="listitem"
            :title="cell.name"
            :aria-label="cell.name"
          >
            <img :src="cell.icon" :alt="cell.name" />
            <b>{{ cell.label }}</b>
          </span>
          <span v-if="!visitProductCells(v).length" class="home-visit-none">—</span>
        </div>
        <small class="home-visit-when">{{ v.visitNo }} · {{ visitWhenLabel(v) }}</small>
      </button>
      <p v-if="!recent.length" class="muted" style="padding: 0.75rem; text-align: center">
        {{ t('recentVisitsEmpty') }}
      </p>
    </div>

    <div v-if="showStockSheet" class="field-picker-sheet" @click.self="showStockSheet = false">
      <div class="field-picker-panel stock-left-panel" role="dialog" aria-modal="true" :aria-label="t('stockLeftDetail')">
        <div class="bottom-sheet-handle" />
        <div class="prod-picker-head">
          <p class="prod-picker-label">{{ t('stockLeftDetail') }}</p>
          <span class="prod-picker-count">{{ trip.stockLeftTotal }}</span>
        </div>
        <div class="stock-left-list">
          <div v-for="item in trip.vanLeftItems" :key="item.key" class="stock-left-row">
            <img class="mobile-prod-icon" :src="stockIcon(item)" alt="" />
            <span>{{ item.productName || item.label }}</span>
            <strong>{{ item.qty }}</strong>
          </div>
          <p v-if="!trip.vanLeftItems.length" class="muted stock-left-empty">{{ t('noStockLeft') }}</p>
        </div>
        <div class="prod-picker-actions">
          <span />
          <button type="button" class="btn btn-primary btn-sm" @click="showStockSheet = false">{{ t('done') }}</button>
        </div>
      </div>
    </div>
  </div>
</template>
