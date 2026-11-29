<script setup>
import { computed, inject, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import http from '@/api/http'
import { useTripStore } from '@/stores/trip'
import { useSyncQueueStore } from '@/stores/syncQueue'
import { useAuthStore } from '@/stores/auth'
import { apiErrorMessage } from '@/utils/apiError'
import PaAvatar from '@/components/PaAvatar.vue'

const router = useRouter()
const route = useRoute()
const trip = useTripStore()
const sync = useSyncQueueStore()
const auth = useAuthStore()
const { t, showGlassToast, openSheet } = inject('fieldUi')

const customers = ref([])
const products = ref([])
const q = ref('')
const showSearch = ref(false)
const showPicker = ref(false)
const balanceOpen = ref(false)
const selectedCustomer = ref(null)
const lines = ref([])
const mode = ref('CASH')
const amountPaid = ref(0)
const remarks = ref('')
const error = ref('')
const saving = ref(false)
const pickIds = reactive({})

const filteredCustomers = computed(() => {
  const s = q.value.trim().toLowerCase()
  if (!s) return customers.value.slice(0, 40)
  return customers.value.filter(
    (c) =>
      c.name?.toLowerCase().includes(s) ||
      c.phone?.includes(s) ||
      c.cityArea?.toLowerCase().includes(s),
  )
})

const billTotal = computed(() =>
  lines.value.reduce((sum, l) => sum + Number(l.rate || 0) * Number(l.qtyDiya || 0), 0),
)

watch(billTotal, (v) => {
  if (mode.value !== 'CREDIT') amountPaid.value = v
})

onMounted(async () => {
  if (trip.state !== 'loaded') {
    openSheet(t('plantOutTitle'), t('needLoadAlert'), () => router.replace({ name: 'helper-plant-out' }))
    return
  }
  const [c, p] = await Promise.all([
    http.get('/customers'),
    http.get('/products', { params: { activeOnly: true } }),
  ])
  customers.value = Array.isArray(c.data) ? c.data : c.data?.content || []
  products.value = (p.data || []).filter((x) => x.status !== 'INACTIVE')
  if (route.query.customerId) {
    const found = customers.value.find((x) => String(x.id) === String(route.query.customerId))
    if (found) selectCustomer(found)
  }
  if (route.query.orderId) {
    remarks.value = `Order #${route.query.orderId}`
  }
})

function selectCustomer(c) {
  selectedCustomer.value = c
  balanceOpen.value = false
}

function addPicked() {
  Object.keys(pickIds).forEach((id) => {
    if (!pickIds[id]) return
    const p = products.value.find((x) => String(x.id) === String(id))
    if (!p) return
    if (lines.value.some((l) => l.productId === p.id)) return
    lines.value.push({
      productId: p.id,
      name: p.name,
      rate: Number(p.defaultRate || p.rate || 0),
      qtyDiya: 1,
      qtyMila: 0,
    })
  })
  Object.keys(pickIds).forEach((k) => delete pickIds[k])
  showPicker.value = false
}

function adjust(line, field, d) {
  line[field] = Math.max(0, (line[field] || 0) + d)
}

function removeLine(idx) {
  lines.value.splice(idx, 1)
}

function setMode(m) {
  mode.value = m
  if (m === 'CREDIT') amountPaid.value = 0
  else amountPaid.value = billTotal.value
}

function uuid() {
  return crypto.randomUUID?.() || `v-${Date.now()}-${Math.random().toString(16).slice(2)}`
}

async function saveVisit() {
  error.value = ''
  if (!selectedCustomer.value) {
    error.value = 'Select a customer'
    return
  }
  if (!lines.value.length) {
    error.value = 'Add products'
    return
  }
  const payload = {
    customerId: selectedCustomer.value.id,
    helperId: auth.user.id,
    lines: lines.value.map((l) => ({
      productId: l.productId,
      qtyDiya: l.qtyDiya || 0,
      qtyMila: l.qtyMila || 0,
    })),
    amountPaid: Number(amountPaid.value) || 0,
    paymentMode: mode.value,
    remarks: remarks.value || null,
    clientRequestId: uuid(),
  }
  saving.value = true
  try {
    if (!navigator.onLine) {
      sync.enqueue(payload)
      trip.recordVisitDelivery(payload.lines, payload.amountPaid)
      router.push({ name: 'helper-success', query: { offline: '1' } })
      return
    }
    await http.post('/visits', payload)
    trip.recordVisitDelivery(payload.lines, payload.amountPaid)
    showGlassToast(t('successTitle'))
    router.push({ name: 'helper-success' })
  } catch (e) {
    if (!e.response) {
      sync.enqueue(payload)
      trip.recordVisitDelivery(payload.lines, payload.amountPaid)
      router.push({ name: 'helper-success', query: { offline: '1' } })
      return
    }
    error.value = apiErrorMessage(e, 'Could not save visit')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="screen active visit-dense">
    <div class="visit-top">
      <button type="button" class="back-link" @click="router.push({ name: 'helper-home' })">←</button>
      <h2 class="screen-title">{{ t('newVisitTitle') }}</h2>
      <span class="van-chip-mini">{{ t('vanNow') }} · {{ trip.vanFullLeft }}</span>
    </div>
    <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>

    <div class="field-tight">
      <label>{{ t('routeCustomers') }}</label>
      <button type="button" class="link-btn" @click="showSearch = !showSearch">{{ t('searchOther') }}</button>
    </div>
    <p class="muted" style="font-size: 0.72rem; margin: 0 0 0.35rem">{{ t('routeHint') }}</p>
    <input v-if="showSearch" v-model="q" type="search" placeholder="Search…" style="margin-bottom: 0.45rem" />
    <div class="route-list-scroll">
      <button
        v-for="c in filteredCustomers"
        :key="c.id"
        type="button"
        class="route-chip"
        :class="{ active: selectedCustomer?.id === c.id }"
        @click="selectCustomer(c)"
      >
        {{ c.name }}
      </button>
    </div>

    <div v-if="selectedCustomer" class="balance-compact">
      <div class="balance-compact-top">
        <div style="display: flex; gap: 0.45rem; align-items: center">
          <PaAvatar :name="selectedCustomer.name" size="sm" />
          <div>
            <strong>{{ selectedCustomer.name }}</strong>
            <small class="muted">{{ selectedCustomer.cityArea || selectedCustomer.phone || '—' }}</small>
          </div>
        </div>
        <button type="button" class="link-btn" @click="balanceOpen = !balanceOpen">{{ t('checkBalance') }}</button>
      </div>
      <div class="balance-kpis">
        <div><span>{{ t('moneyDue') }}</span><strong>₹{{ selectedCustomer.outstanding ?? selectedCustomer.balance ?? 0 }}</strong></div>
        <div><span>{{ t('emptyJars') }}</span><strong>{{ selectedCustomer.emptyJars ?? 0 }}</strong></div>
      </div>
      <p v-if="balanceOpen" class="muted" style="font-size: 0.72rem; margin: 0.35rem 0 0">{{ t('balanceNote') }}</p>
    </div>

    <div class="field-tight" style="margin-top: 0.75rem">
      <label>{{ t('productsDiyaMila') }}</label>
      <button type="button" class="link-btn" @click="showPicker = !showPicker">{{ t('selectProducts') }}</button>
    </div>
    <p class="muted" style="font-size: 0.72rem">{{ t('dmLegend') }}</p>
    <div v-if="showPicker" class="prod-picker">
      <button
        v-for="p in products"
        :key="p.id"
        type="button"
        class="prod-pick"
        :class="{ 'is-selected': pickIds[p.id] }"
        @click="pickIds[p.id] = !pickIds[p.id]"
      >
        {{ p.name }}
      </button>
      <button type="button" class="btn btn-primary btn-sm" style="grid-column: 1 / -1" @click="addPicked">
        {{ t('addSelected') }}
      </button>
    </div>

    <div v-for="(line, idx) in lines" :key="line.productId" class="dm-row">
      <div class="dm-label">
        <strong>{{ line.name }}</strong>
        <small>₹{{ line.rate }}</small>
      </div>
      <div class="dm-cols">
        <div>
          <span class="dm-col-label" v-html="t('diyaLabel')" />
          <div class="stepper">
            <button type="button" @click="adjust(line, 'qtyDiya', -1)">−</button>
            <strong>{{ line.qtyDiya }}</strong>
            <button type="button" @click="adjust(line, 'qtyDiya', 1)">+</button>
          </div>
        </div>
        <div>
          <span class="dm-col-label" v-html="t('milaLabel')" />
          <div class="stepper">
            <button type="button" @click="adjust(line, 'qtyMila', -1)">−</button>
            <strong>{{ line.qtyMila }}</strong>
            <button type="button" @click="adjust(line, 'qtyMila', 1)">+</button>
          </div>
        </div>
      </div>
      <button type="button" class="line-remove" @click="removeLine(idx)">×</button>
    </div>

    <div class="sale-total-bar" style="margin-top: 0.65rem">
      <span>{{ t('billable') }}</span>
      <strong>₹{{ billTotal }}</strong>
    </div>

    <div class="form-field" style="margin-top: 0.65rem">
      <label>{{ t('payment') }}</label>
      <div class="modes modes-tight">
        <button type="button" :class="{ active: mode === 'CASH' }" @click="setMode('CASH')">Cash</button>
        <button type="button" :class="{ active: mode === 'UPI' }" @click="setMode('UPI')">UPI</button>
        <button type="button" :class="{ active: mode === 'BANK' }" @click="setMode('BANK')">Bank</button>
        <button type="button" :class="{ active: mode === 'CREDIT' }" @click="setMode('CREDIT')">Credit</button>
      </div>
    </div>
    <div class="form-field">
      <label>{{ t('amountPaid') }}</label>
      <input v-model.number="amountPaid" type="number" min="0" />
    </div>
    <div class="form-field">
      <label>{{ t('remarks') }}</label>
      <input v-model="remarks" type="text" />
    </div>

    <div class="sticky-cta">
      <button type="button" class="full-btn" :disabled="saving" @click="saveVisit">
        {{ saving ? '…' : t('saveVisit') }}
      </button>
      <p class="muted" style="text-align: center; font-size: 0.72rem; margin: 0.35rem 0 0">{{ t('offlineHint') }}</p>
    </div>
  </div>
</template>
