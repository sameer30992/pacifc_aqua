<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { inject } from 'vue'
import http from '@/api/http'
import { useTripStore } from '@/stores/trip'
import { useOrdersInboxStore } from '@/stores/ordersInbox'
import PaAvatar from '@/components/PaAvatar.vue'

const router = useRouter()
const trip = useTripStore()
const inbox = useOrdersInboxStore()
const { t, showGlassToast } = inject('fieldUi')

const stats = ref({ visits: 0, collected: 0, pending: 0, empties: 0 })
const recent = ref([])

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

async function loadHome() {
  await trip.refreshFromServer()
  await inbox.refresh()
  try {
    const today = new Date()
    const from = today.toISOString().slice(0, 10)
    const { data } = await http.get('/visits', { params: { from, to: from, page: 0, size: 20 } })
    const items = data?.content || data?.items || []
    recent.value = items.slice(0, 6)
    stats.value.visits = items.length
    stats.value.collected = items.reduce((s, v) => s + Number(v.amountPaid || 0), 0)
    stats.value.pending = items.reduce((s, v) => s + Number(v.balance || 0), 0)
    stats.value.empties = items.reduce(
      (s, v) => s + (v.lines || []).reduce((a, l) => a + Number(l.qtyMila || 0), 0),
      0,
    )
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
    <article class="trip-card">
      <div class="trip-card-top">
        <div>
          <small>{{ t('todayTrip') }}</small>
          <strong id="tripStatusLabel">{{ statusLabel }}</strong>
        </div>
        <button type="button" class="btn-mini" @click="tripAction">{{ tripBtnLabel }}</button>
      </div>
      <div class="trip-steps">
        <button
          type="button"
          class="trip-step"
          :class="{ active: trip.state === 'none', done: trip.state !== 'none' }"
          @click="router.push({ name: 'helper-plant-out' })"
        >
          <span>1</span><small>{{ t('stepLoad') }}</small>
        </button>
        <div class="trip-line" :class="{ 'is-on': trip.state === 'loaded', 'is-done': trip.state === 'closed' }" />
        <button
          type="button"
          class="trip-step"
          :class="{ active: trip.state === 'loaded', done: trip.state === 'closed' }"
          @click="primaryAction"
        >
          <span>2</span><small>{{ t('stepDeliver') }}</small>
        </button>
        <div class="trip-line" :class="{ 'is-done': trip.state === 'closed' }" />
        <button
          type="button"
          class="trip-step"
          :class="{ active: trip.state === 'loaded', done: trip.state === 'closed' }"
          @click="router.push({ name: 'helper-plant-in' })"
        >
          <span>3</span><small>{{ t('stepReturn') }}</small>
        </button>
      </div>
      <div class="van-stock">
        <div>
          <span>{{ t('vanFull') }}</span>
          <strong>{{ trip.vanFullLeft }}</strong>
        </div>
        <div>
          <span>{{ t('vanEmpty') }}</span>
          <strong>{{ trip.emptiesInVan }}</strong>
        </div>
        <div>
          <span>{{ t('vanCash') }}</span>
          <strong>{{ inr(trip.cashInHand) }}</strong>
        </div>
      </div>
    </article>

    <div class="stats">
      <div class="stat"><span>{{ t('visits') }}</span><strong>{{ stats.visits }}</strong></div>
      <div class="stat"><span>{{ t('collected') }}</span><strong>{{ inr(stats.collected) }}</strong></div>
      <div class="stat"><span>{{ t('pending') }}</span><strong>{{ inr(stats.pending) }}</strong></div>
      <div class="stat"><span>{{ t('empties') }}</span><strong>{{ stats.empties }}</strong></div>
    </div>

    <div class="sticky-cta">
      <button type="button" class="full-btn" @click="primaryAction">{{ primaryLabel }}</button>
      <button type="button" class="ghost-full" @click="router.push({ name: 'helper-orders' })">
        {{ t('openOrders') }}
        <span v-if="inbox.unreadCount" class="badge badge-pending">{{ inbox.unreadCount }}</span>
      </button>
    </div>

    <div v-if="inbox.latestUnread" class="home-order-toast">
      <div class="home-order-toast-ico" aria-hidden="true">
        <svg viewBox="0 0 24 24"><path d="M6 8h12l-1 11H7L6 8Zm3-3h6l1 3H8l1-3Z" fill="none" stroke="currentColor" stroke-width="1.8"/></svg>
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
        class="sale-row tap-row has-avatar"
        @click="router.push({ name: 'helper-visit-detail', params: { id: v.id } })"
      >
        <PaAvatar :name="v.customerName" size="sm" />
        <div>
          <strong>{{ v.customerName }}</strong>
          <small>{{ v.visitNo }} · {{ v.paymentStatus }}</small>
        </div>
        <strong>{{ inr(v.amountTotal) }}</strong>
      </button>
      <p v-if="!recent.length" class="muted" style="padding: 0.75rem; text-align: center">No visits today</p>
    </div>
  </div>
</template>
