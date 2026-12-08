<script setup>
import { inject, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '@/api/http'
import CustomerSuggestField from '@/components/CustomerSuggestField.vue'
import PersonAvatar from '@/components/PersonAvatar.vue'
import ProductQtyPills from '@/components/ProductQtyPills.vue'
import FieldSkeleton from '@/components/FieldSkeleton.vue'
import { useAuthStore } from '@/stores/auth'
import { useCustomersStore } from '@/stores/customers'

const router = useRouter()
const auth = useAuthStore()
const customersStore = useCustomersStore()
const { t } = inject('fieldUi')
const filter = ref('today')
const tripId = ref(null)
const q = ref('')
const rows = ref([])
const trips = ref([])
const loading = ref(false)
const productById = reactive({})
let searchTimer = null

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

function range() {
  const to = todayKey()
  if (filter.value === 'all') {
    return { from: '2020-01-01', to }
  }
  if (filter.value === 'week') {
    const d = new Date()
    d.setDate(d.getDate() - 7)
    const from = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(d)
    return { from, to }
  }
  return { from: to, to }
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

function visitMoneyHint(v) {
  const bal = Number(v.balance || 0)
  const total = Number(v.amountTotal || 0)
  if (bal > 0) return { text: t('visitDue', { amount: inr(bal) }), cls: 'is-due' }
  if (total > 0) return { text: t('visitPaid'), cls: 'is-paid' }
  return { text: t('visitNoBill'), cls: 'is-mute' }
}

function visitMeta(v) {
  const parts = [v.visitNo]
  if (v.tripId) parts.push(t('visitMetaTrip', { n: v.tripId }))
  parts.push(visitWhenLabel(v))
  return parts.join(' · ')
}

function tripLabel(id) {
  return t('visitTripLabel', { n: id })
}

function setFilter(next) {
  filter.value = next
  tripId.value = null
  loadTrips()
  load()
}

function setTrip(id) {
  tripId.value = id
  load()
}

function scheduleLoad() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(() => load(), 280)
}

function onCustomerQueryUpdate(v) {
  q.value = v
  scheduleLoad()
}

function selectCustomer(c) {
  q.value = c.name || c.phone || ''
  load()
}

function clearCustomerSearch() {
  q.value = ''
  load()
}

async function loadProducts() {
  try {
    const { data } = await http.get('/products', { params: { activeOnly: true } })
    Object.keys(productById).forEach((k) => delete productById[k])
    ;(data || []).forEach((p) => {
      productById[p.id] = p
    })
  } catch {
    /* icons fall back by name */
  }
}

async function loadTrips() {
  try {
    const { from, to } = range()
    const { data } = await http.get('/plant-trips', { params: { from, to } })
    const mineId = auth.user?.id
    trips.value = (Array.isArray(data) ? data : [])
      .filter((row) => !mineId || Number(row.helperId) === Number(mineId))
      .sort((a, b) => new Date(b.startedAt || 0) - new Date(a.startedAt || 0))
  } catch {
    trips.value = []
  }
}

async function load() {
  loading.value = true
  try {
    const { from, to } = range()
    const { data } = await http.get('/visits', {
      params: {
        from,
        to,
        q: q.value.trim() || undefined,
        tripId: tripId.value || undefined,
        page: 0,
        size: 80,
      },
    })
    rows.value = data?.content || data?.items || []
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  customersStore.ensureLoaded()
  await loadProducts()
  await loadTrips()
  await load()
})
</script>

<template>
  <div class="screen active helper-visits">
    <h2 class="screen-title">{{ t('myVisits') }}</h2>

    <CustomerSuggestField
      :model-value="q"
      wrap-class="visit-search"
      :placeholder="t('visitSearchPh')"
      :aria-label="t('visitSearchPh')"
      @update:model-value="onCustomerQueryUpdate"
      @select="selectCustomer"
      @clear="clearCustomerSearch"
      @enter="load"
    />

    <div class="modes modes-tight" style="margin-bottom: 0.45rem">
      <button type="button" :class="{ active: filter === 'today' }" @click="setFilter('today')">{{ t('filterToday') }}</button>
      <button type="button" :class="{ active: filter === 'week' }" @click="setFilter('week')">{{ t('filterWeek') }}</button>
      <button type="button" :class="{ active: filter === 'all' }" @click="setFilter('all')">{{ t('filterAll') }}</button>
    </div>

    <div v-if="trips.length" class="modes modes-tight visit-trip-modes" style="margin-bottom: 0.65rem">
      <button type="button" :class="{ active: tripId == null }" @click="setTrip(null)">{{ t('visitTripAll') }}</button>
      <button
        v-for="tr in trips"
        :key="tr.id"
        type="button"
        :class="{ active: Number(tripId) === Number(tr.id) }"
        @click="setTrip(tr.id)"
      >
        {{ tripLabel(tr.id) }}
      </button>
    </div>

    <div class="list-card">
      <FieldSkeleton v-if="loading && !rows.length" variant="visit-row" :count="5" />
      <button
        v-for="v in rows"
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
      <p v-if="!loading && !rows.length" class="muted" style="padding: 0.85rem; text-align: center">No visits</p>
    </div>
  </div>
</template>
