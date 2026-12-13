<script setup>
import { computed, inject, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import http from '@/api/http'
import { useTripStore } from '@/stores/trip'
import { useSyncQueueStore } from '@/stores/syncQueue'
import { useAuthStore } from '@/stores/auth'
import { useCustomersStore } from '@/stores/customers'
import { apiErrorMessage } from '@/utils/apiError'
import { moneyRangeError } from '@/utils/money'
import { onProductIconError, productIcon } from '@/utils/productIcon'
import { productAllowsEmpty } from '@/utils/productEmpty'
import IosSelectField from '@/components/IosSelectField.vue'
import PaAvatar from '@/components/PaAvatar.vue'
import PersonAvatar from '@/components/PersonAvatar.vue'
import FieldSkeleton from '@/components/FieldSkeleton.vue'

const router = useRouter()
const route = useRoute()
const trip = useTripStore()
const sync = useSyncQueueStore()
const auth = useAuthStore()
const customersStore = useCustomersStore()
const { t, showGlassToast, openSheet } = inject('fieldUi')

const products = ref([])
const q = ref('')
const searchFocused = ref(false)
const showPicker = ref(false)
const selectedCustomer = ref(null)

const displayCustomer = computed(() => {
  const c = selectedCustomer.value
  if (!c?.id) return c
  const live = customersStore.byId(c.id)
  return live ? { ...c, ...live } : c
})
const lines = ref([])
const mode = ref('CASH')
const amountPaid = ref(0)
const remarks = ref('')
const error = ref('')
const saving = ref(false)
const bootLoading = ref(true)
let lineUid = 0

const payModeOptions = [
  { value: 'CASH', label: 'Cash', ico: '₹' },
  { value: 'UPI', label: 'UPI', ico: '⌁' },
  { value: 'BANK', label: 'Bank', ico: '⌂' },
  { value: 'CREDIT', label: 'Credit', ico: '◷' },
]

const SUGGEST_LIMIT = 20

const filteredCustomers = computed(() => {
  const raw = q.value.trim()
  const s = raw.toLowerCase()
  const digits = raw.replace(/\D/g, '')
  const list = customersStore.list
  if (!raw) return list.slice(0, SUGGEST_LIMIT)
  return list
    .filter((c) => {
      const name = c.name?.toLowerCase() || ''
      const phone = String(c.phone || '').replace(/\D/g, '')
      const area = c.cityArea?.toLowerCase() || ''
      return (
        (s && (name.includes(s) || area.includes(s))) ||
        (digits && phone.includes(digits))
      )
    })
    .slice(0, SUGGEST_LIMIT)
})

const showCustomerSearch = computed(() => !selectedCustomer.value)
const showSuggestions = computed(() => showCustomerSearch.value && searchFocused.value)

const billTotal = computed(() =>
  lines.value.reduce((sum, l) => sum + Number(l.rate || 0) * Number(l.qtyDiya || 0), 0),
)

/** Only products loaded on this plant trip (still in van or already on this bill). */
const vanStockByProductId = computed(() => {
  const map = new Map()
  for (const l of trip.lines || []) {
    const pid = Number(l.productId)
    const left = Math.max(0, (l.qtyLifted || 0) - (l.qtyDelivered || 0))
    if ((l.qtyLifted || 0) > 0) map.set(pid, left)
  }
  return map
})

/** Prefer catalog rows; fall back to trip line so van SKUs stay pickable if inactive/missing. */
const vanProducts = computed(() => {
  const byId = new Map(products.value.map((p) => [Number(p.id), p]))
  const out = []
  for (const [pid] of vanStockByProductId.value) {
    const catalog = byId.get(pid)
    if (catalog) {
      out.push(catalog)
      continue
    }
    const line = (trip.lines || []).find((l) => Number(l.productId) === pid)
    out.push({
      id: pid,
      name: line?.productName || `Product #${pid}`,
      productName: line?.productName,
      defaultRate: 0,
      rate: 0,
      unit: '',
      category: '',
      imagePath: null,
    })
  }
  return out
})

const availableProducts = computed(() =>
  vanProducts.value.filter((p) => canPickProduct(p)),
)

function stockLeftFor(productId) {
  return vanStockByProductId.value.get(Number(productId)) ?? 0
}

/** Jars with 0 full stock can still be added for empty returns. */
function canPickProduct(p) {
  if (!p) return false
  if (lines.value.some((l) => Number(l.productId) === Number(p.id))) return false
  const left = stockLeftFor(p.id)
  if (left > 0) return true
  return productAllowsEmpty(p)
}

function pickerStockLabel(p) {
  const left = stockLeftFor(p.id)
  if (left > 0) return `${left} left`
  if (productAllowsEmpty(p)) return '0 left · empty OK'
  return '0 left'
}

const addProductLabel = computed(() =>
  lines.value.length ? `＋ ${t('addAnotherProduct')}` : `＋ ${t('addProduct')}`,
)

/** Empty-state copy: never say “tap below” when the add button is disabled. */
const productsEmptyHint = computed(() => {
  if (availableProducts.value.length) return t('noProductsYet')
  if (!vanProducts.value.length) return t('noVanProducts')
  return t('noStockLeft')
})

const customerDue = computed(() =>
  Number(displayCustomer.value?.outstanding ?? displayCustomer.value?.due ?? 0),
)

const paidDisplay = computed(() => amountPaid.value)

onMounted(async () => {
  bootLoading.value = true
  try {
  await trip.refreshFromServer()
  if (trip.state !== 'loaded') {
    openSheet(t('plantOutTitle'), t('needLoadAlert'), () => router.replace({ name: 'helper-plant-out' }))
    return
  }
  const [, p] = await Promise.all([
    customersStore.ensureLoaded(),
    http.get('/products', { params: { activeOnly: true } }),
  ])
  products.value = (p.data || []).filter((x) => x.status !== 'INACTIVE')
  if (route.query.customerId) {
    const found = customersStore.byId(route.query.customerId)
    if (found) selectCustomer(found)
  } else if (trip.nextStop?.customerId) {
    const found = customersStore.byId(trip.nextStop.customerId)
    if (found) {
      selectCustomer(found)
    } else {
      selectCustomer({
        id: trip.nextStop.customerId,
        name: trip.nextStop.customerName,
        phone: trip.nextStop.customerPhone,
      })
    }
    // Prefill standing daily + merged order qty from next stop
    for (const pl of trip.nextStop.products || []) {
      const p = products.value.find((x) => Number(x.id) === Number(pl.productId))
      if (!p) continue
      const left = stockLeftFor(p.id)
      const want = Math.max(0, Number(pl.qty) || 0)
      if (want <= 0 && !productAllowsEmpty(p)) continue
      lines.value.push({
        uid: `fv${++lineUid}`,
        productId: p.id,
        name: p.name,
        imagePath: p.imagePath,
        unit: p.unit,
        category: p.category,
        rate: Number(p.defaultRate || p.rate || 0),
        qtyDiya: Math.min(want || 0, left),
        qtyMila: 0,
      })
    }
  }
  if (route.query.orderId) {
    remarks.value = `Order #${route.query.orderId}`
  }
  } finally {
    bootLoading.value = false
  }
})

function inr(n) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(n || 0)
}

function selectCustomer(c) {
  selectedCustomer.value = c
  q.value = ''
  searchFocused.value = false
}

function clearCustomer() {
  selectedCustomer.value = null
  q.value = ''
  searchFocused.value = false
}

function onSearchFocus() {
  searchFocused.value = true
}

function onSearchBlur() {
  window.setTimeout(() => {
    searchFocused.value = false
  }, 160)
}

function formatPhone(phone) {
  const raw = String(phone || '').replace(/\D/g, '')
  if (raw.length === 10) return `${raw.slice(0, 5)} ${raw.slice(5)}`
  if (raw.length) return raw
  return '—'
}

function telHref(phone) {
  const digits = String(phone || '').replace(/\D/g, '')
  return digits ? `tel:${digits}` : ''
}

function openPicker() {
  showPicker.value = true
}

function closePicker() {
  showPicker.value = false
}

/** Tap product to add immediately (same as admin billing). */
function pickProduct(p) {
  if (!canPickProduct(p)) return
  const left = stockLeftFor(p.id)
  const emptyOk = productAllowsEmpty(p)
  lines.value.push({
    uid: `fv${++lineUid}`,
    productId: p.id,
    name: p.name,
    imagePath: p.imagePath,
    unit: p.unit,
    category: p.category,
    rate: Number(p.defaultRate || p.rate || 0),
    qtyDiya: left > 0 ? Math.min(1, left) : 0,
    qtyMila: left > 0 ? 0 : emptyOk ? 1 : 0,
  })
  if (!availableProducts.value.length) showPicker.value = false
}

function allowsEmpty(line) {
  return productAllowsEmpty(line) || productAllowsEmpty(products.value.find((p) => Number(p.id) === Number(line.productId)))
}

function maxGivenFor(line) {
  return stockLeftFor(line.productId)
}

function adjust(line, field, d) {
  if (field === 'qtyMila' && !allowsEmpty(line)) {
    line.qtyMila = 0
    return
  }
  const next = Math.max(0, (line[field] || 0) + d)
  if (field === 'qtyDiya') {
    const max = maxGivenFor(line)
    if (next > max) {
      line.qtyDiya = max
      error.value = t('givenExceedsVan', { name: line.name, n: max })
      return
    }
    error.value = ''
  }
  line[field] = next
}

function canIncreaseGiven(line) {
  return (line.qtyDiya || 0) < maxGivenFor(line)
}

function removeLine(uid) {
  lines.value = lines.value.filter((l) => l.uid !== uid)
}

function setMode(m) {
  mode.value = m
  if (m === 'CREDIT') amountPaid.value = 0
}

function onPaidInput(ev) {
  const raw = ev?.target?.value
  if (raw === '' || raw == null) {
    amountPaid.value = 0
    return
  }
  amountPaid.value = Math.max(0, Number(raw) || 0)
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
  for (const line of lines.value) {
    const max = maxGivenFor(line)
    if ((line.qtyDiya || 0) > max) {
      error.value = t('givenExceedsVan', { name: line.name, n: max })
      return
    }
    if (!allowsEmpty(line) && (line.qtyMila || 0) > 0) {
      line.qtyMila = 0
    }
    const given = Number(line.qtyDiya || 0)
    const empty = allowsEmpty(line) ? Number(line.qtyMila || 0) : 0
    if (given === 0 && empty === 0) {
      error.value = t('lineNeedsQty', { name: line.name })
      return
    }
  }
  const visitLines = lines.value
    .map((l) => ({
      productId: l.productId,
      qtyDiya: Number(l.qtyDiya || 0),
      qtyMila: allowsEmpty(l) ? Number(l.qtyMila || 0) : 0,
    }))
    .filter((l) => l.qtyDiya > 0 || l.qtyMila > 0)
  if (!visitLines.length) {
    error.value = t('lineNeedsQty', { name: t('addProduct') })
    return
  }
  const paidErr = moneyRangeError(amountPaid.value, t('amountCollected'))
  if (paidErr) {
    error.value = paidErr
    return
  }
  const payload = {
    customerId: selectedCustomer.value.id,
    helperId: auth.user.id,
    lines: visitLines,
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
      showGlassToast(t('successTitle'), t('queuedSync'), 'is-success')
      router.replace({ name: 'helper-home' })
      return
    }
    await http.post('/visits', payload)
    trip.recordVisitDelivery(payload.lines, payload.amountPaid)
    // Refresh rolling next-stop / remaining so home reflects this visit
    try {
      await trip.refreshFromServer()
    } catch {
      /* home will refresh on mount */
    }
    showGlassToast(t('successTitle'))
    router.replace({ name: 'helper-home' })
  } catch (e) {
    if (!e.response) {
      sync.enqueue(payload)
      trip.recordVisitDelivery(payload.lines, payload.amountPaid)
      showGlassToast(t('successTitle'), t('queuedSync'), 'is-success')
      router.replace({ name: 'helper-home' })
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
    <div
      v-if="saving"
      class="helper-profile-busy"
      role="status"
      aria-live="polite"
      aria-busy="true"
    >
      <div class="helper-profile-busy-card">
        <span class="helper-profile-spinner" aria-hidden="true" />
        <span>{{ t('visitSaving') }}</span>
      </div>
    </div>

    <div class="visit-top">
      <button type="button" class="back-link" aria-label="Back" @click="router.push({ name: 'helper-home' })"></button>
      <h2 class="screen-title">{{ t('newVisitTitle') }}</h2>
    </div>
    <FieldSkeleton v-if="bootLoading" variant="visit-boot" />
    <template v-else>
    <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>

    <div v-if="showCustomerSearch" class="visit-customer-search" :class="{ 'is-open': showSuggestions }">
      <label>{{ t('routeCustomers') }}</label>
      <div class="visit-search-wrap">
        <input
          v-model="q"
          type="search"
          inputmode="search"
          autocomplete="off"
          :placeholder="t('customerSearchPlaceholder')"
          class="visit-search"
          @focus="onSearchFocus"
          @blur="onSearchBlur"
        />
        <div v-if="showSuggestions" class="visit-customer-results" role="listbox">
          <button
            v-for="c in filteredCustomers"
            :key="c.id"
            type="button"
            class="visit-customer-row"
            @mousedown.prevent
            @click="selectCustomer(c)"
          >
            <PaAvatar :name="c.name" :photo="c.avatarPath" size="sm" />
            <div class="visit-customer-main">
              <strong>{{ c.name }}</strong>
              <small>
                <span class="visit-row-phone">{{ formatPhone(c.phone) }}</span>
                <span v-if="c.cityArea"> · {{ c.cityArea }}</span>
              </small>
            </div>
            <div v-if="Number(c.outstanding || 0) > 0" class="visit-customer-due warn">
              {{ inr(c.outstanding) }}
            </div>
          </button>
          <p v-if="q.trim() && !filteredCustomers.length" class="muted visit-customer-empty">
            {{ t('noCustomerMatch') }}
          </p>
        </div>
      </div>
    </div>

    <div v-else class="deliver-parties field-customer-card">
      <div class="deliver-party deliver-party-customer">
        <PersonAvatar
          type="customer"
          :name="displayCustomer.name"
          :photo="displayCustomer.avatarPath"
          :phone="displayCustomer.phone"
          :address="displayCustomer.cityArea"
          :card-no="displayCustomer.cardNo"
          :balance="displayCustomer.outstanding"
          size="lg"
        />
        <div class="deliver-party-text">
          <strong>{{ displayCustomer.name }}</strong>
          <a
            v-if="telHref(displayCustomer.phone)"
            class="phone-call-pill"
            :href="telHref(displayCustomer.phone)"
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
            {{ formatPhone(displayCustomer.phone) }}
          </a>
          <small>
            {{ t('moneyDue') }}
            <b class="warn">{{ inr(customerDue) }}</b>
            <span v-if="displayCustomer.cityArea"> · {{ displayCustomer.cityArea }}</span>
          </small>
        </div>
        <button type="button" class="link-btn" @click="clearCustomer">{{ t('changeCustomer') }}</button>
      </div>
    </div>

    <div class="list-card field-products">
      <div class="dm-head">
        <label style="margin: 0">{{ t('productsDiyaMila') }}</label>
      </div>

      <div v-if="lines.length" class="dm-cols visit-dm-cols" aria-hidden="true">
        <span class="dm-col-label dm-col-prod"><strong>Product</strong></span>
        <span class="dm-col-label" v-html="t('diyaLabel')" />
        <span class="dm-col-label" v-html="t('milaLabel')" />
        <span class="dm-col-del" />
      </div>

      <div
        v-for="line in lines"
        :key="line.uid"
        class="dm-row field-prod-line visit-prod-line"
      >
        <div class="dm-prod">
          <span class="dm-prod-media">
            <img class="mobile-prod-icon" :src="productIcon(line)" alt="" @error="onProductIconError" />
          </span>
          <span class="dm-prod-name">
            <strong>{{ line.name }}</strong>
            <small class="muted">₹{{ line.rate }}</small>
          </span>
        </div>
        <div class="stepper" aria-label="Given qty">
          <button type="button" aria-label="Decrease given" @click="adjust(line, 'qtyDiya', -1)">−</button>
          <strong class="stepper-val">{{ line.qtyDiya }}</strong>
          <button
            type="button"
            aria-label="Increase given"
            :disabled="!canIncreaseGiven(line)"
            @click="adjust(line, 'qtyDiya', 1)"
          >
            +
          </button>
        </div>
        <div v-if="allowsEmpty(line)" class="stepper" aria-label="Empty qty">
          <button type="button" aria-label="Decrease empty" @click="adjust(line, 'qtyMila', -1)">−</button>
          <strong class="stepper-val">{{ line.qtyMila }}</strong>
          <button type="button" aria-label="Increase empty" @click="adjust(line, 'qtyMila', 1)">+</button>
        </div>
        <span v-else class="dm-empty-na" title="Empty return only for jars">—</span>
        <button
          type="button"
          class="line-remove"
          title="Remove"
          :aria-label="`Remove ${line.name}`"
          @click="removeLine(line.uid)"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
              d="M4 7h16M10 11v6M14 11v6M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2"
            />
          </svg>
        </button>
      </div>

      <p v-if="!lines.length" class="muted add-bill-empty">
        {{ productsEmptyHint }}
      </p>

      <button
        type="button"
        class="btn btn-ghost btn-sm add-prod-btn"
        :disabled="!availableProducts.length"
        @click="openPicker"
      >
        {{ addProductLabel }}
      </button>
      <p
        v-if="lines.length && !availableProducts.length"
        class="muted"
        style="margin: 0.45rem 0 0; font-size: 0.72rem; text-align: center"
      >
        {{ vanProducts.length ? t('noStockLeft') : t('noVanProducts') }}
      </p>
    </div>

    <div class="deliver-pay">
      <div class="deliver-pay-head">
        <div>
          <span class="deliver-pay-kicker">{{ t('thisBill') }}</span>
          <strong class="deliver-pay-total">{{ inr(billTotal) }}</strong>
        </div>
        <div class="deliver-pay-due">
          <span class="deliver-pay-kicker">{{ t('priorDue') }}</span>
          <strong class="warn">{{ inr(customerDue) }}</strong>
        </div>
      </div>

      <div class="deliver-tender-row">
        <div class="deliver-tender deliver-tender-amount">
          <label for="field-amount-collected">{{ t('amountCollected') }}</label>
          <div class="deliver-tender-input">
            <span aria-hidden="true">₹</span>
            <input
              id="field-amount-collected"
              :value="paidDisplay"
              type="number"
              min="0"
              inputmode="numeric"
              placeholder="0"
              @input="onPaidInput"
            />
          </div>
        </div>
        <div class="deliver-tender deliver-tender-mode">
          <span class="deliver-tender-label">{{ t('payment') }}</span>
          <IosSelectField
            :model-value="mode"
            class="deliver-pay-select"
            :options="payModeOptions"
            :aria-label="t('payment')"
            placeholder="Mode"
            @update:model-value="setMode"
          />
        </div>
      </div>
    </div>

    <div class="form-field">
      <label>{{ t('remarks') }}</label>
      <input v-model="remarks" type="text" :placeholder="t('remarksPlaceholder')" />
    </div>

    <div class="visit-save-cta">
      <button type="button" class="full-btn" :disabled="saving" @click="saveVisit">
        {{ saving ? t('visitSaving') : t('saveVisit') }}
      </button>
    </div>

    <div v-if="showPicker" class="field-picker-sheet" @click.self="closePicker">
      <div class="field-picker-panel" role="dialog" aria-modal="true" :aria-label="t('selectProducts')">
        <div class="bottom-sheet-handle" />
        <div class="prod-picker-head">
          <p class="prod-picker-label">{{ t('selectProducts') }}</p>
          <span class="prod-picker-count">{{ lines.length }} on bill</span>
        </div>
        <div class="field-picker-grid">
          <button
            v-for="p in vanProducts"
            :key="p.id"
            type="button"
            class="field-pick"
            :class="{
              'is-selected': lines.some((l) => l.productId === p.id),
              'is-used': lines.some((l) => l.productId === p.id),
            }"
            :disabled="!canPickProduct(p)"
            @click="pickProduct(p)"
          >
            <img :src="productIcon(p)" alt="" @error="onProductIconError" />
            <strong>{{ p.name }}</strong>
            <span>₹{{ p.defaultRate ?? p.rate }} · {{ pickerStockLabel(p) }}</span>
          </button>
          <p v-if="!vanProducts.length" class="muted" style="grid-column: 1 / -1; text-align: center; margin: 0.75rem 0">
            {{ t('noVanProducts') }}
          </p>
        </div>
        <div class="prod-picker-actions">
          <span />
          <button type="button" class="btn btn-primary btn-sm" @click="closePicker">{{ t('done') }}</button>
        </div>
      </div>
    </div>
    </template>
  </div>
</template>
