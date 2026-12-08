<script setup>
import { computed, inject, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import http from '@/api/http'
import CustomerCardChip from '@/components/CustomerCardChip.vue'
import FieldSkeleton from '@/components/FieldSkeleton.vue'
import IosDateField from '@/components/IosDateField.vue'
import IosSelectField from '@/components/IosSelectField.vue'
import PersonAvatar from '@/components/PersonAvatar.vue'
import { useCustomersStore } from '@/stores/customers'
import { useOrdersInboxStore } from '@/stores/ordersInbox'
import { useTripStore } from '@/stores/trip'
import { apiErrorMessage } from '@/utils/apiError'
import { onProductIconError, productIcon } from '@/utils/productIcon'

function todayIsoKolkata() {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date())
}

/** Local calendar YYYY-MM-DD → Instant at 10:00 Asia/Kolkata (stable schedule day). */
function scheduleIsoFromDate(dateStr) {
  const day = String(dateStr || '').trim()
  if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) return new Date().toISOString()
  return `${day}T10:00:00+05:30`
}

const router = useRouter()
const route = useRoute()
const customersStore = useCustomersStore()
const inbox = useOrdersInboxStore()
const trip = useTripStore()
const { t, showGlassToast } = inject('fieldUi')

const bootLoading = ref(true)
const saving = ref(false)
const error = ref('')
const products = ref([])
const q = ref('')
const searchFocused = ref(false)
const selectedCustomer = ref(null)
const orderLines = ref([])
const showPicker = ref(false)
const notes = ref('')
const deliveryAddress = ref('')
const mapLink = ref('')
const addressSuggestions = ref([])
const addressSuggestOpen = ref(false)
const scheduleDate = ref(todayIsoKolkata())
const rollings = ref([])
const selectedRollingId = ref('')
const rollingDetail = ref(null)
const loadingRolling = ref(false)
const activeInsertIndex = ref(0)
const draggingOrder = ref(false)
let lineUid = 0
let addressSuggestTimer = null
let dragPointerId = null

const SUGGEST_LIMIT = 20

const displayCustomer = computed(() => {
  const c = selectedCustomer.value
  if (!c?.id) return c
  const live = customersStore.byId(c.id)
  return live ? { ...c, ...live } : c
})

const filteredCustomers = computed(() => {
  const raw = q.value.trim()
  const s = raw.toLowerCase()
  const digits = raw.replace(/\D/g, '')
  const list = customersStore.list || []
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

const isScheduleToday = computed(() => scheduleDate.value === todayIsoKolkata())

const rollingOptions = computed(() => {
  const list = (rollings.value || []).map((r) => {
    const bits = []
    if (r.type === 'NEW_ORDERS') bits.push('New Orders')
    else if (r.type === 'STANDARD_DAILY') bits.push('Standard Daily')
    if (r.crew?.driverName) bits.push(`${t('fieldOrderDriver')} · ${r.crew.driverName}`)
    if (r.sessionStatus === 'LOADED') bits.push('In progress')
    else if (r.sessionStatus === 'CLOSED') bits.push('Closed today')
    if (r.doneToday != null && r.pendingToday != null) {
      bits.push(`${r.doneToday} done · ${r.pendingToday} open`)
    } else if (r.stopCount != null) {
      bits.push(`${r.stopCount} stops`)
    }
    return {
      value: r.id,
      label: r.name || `Rolling #${r.id}`,
      sub: bits.filter(Boolean).join(' · '),
    }
  })
  return [
    { value: '', label: t('fieldOrderRollingNone'), sub: t('fieldOrderRollingNoneSub') },
    ...list,
  ]
})

const showRollingQueue = computed(
  () => isScheduleToday.value && !!selectedRollingId.value && !!rollingDetail.value,
)

const doneStops = computed(() =>
  (rollingDetail.value?.stops || []).filter((s) => s.visitedToday),
)

const activeStops = computed(() =>
  (rollingDetail.value?.stops || []).filter((s) => !s.visitedToday),
)

const previewQueue = computed(() => {
  if (!showRollingQueue.value || !selectedCustomer.value?.id) {
    return { done: doneStops.value, active: activeStops.value }
  }
  const cid = Number(selectedCustomer.value.id)
  const done = doneStops.value.slice()
  const active = activeStops.value.filter((s) => Number(s.customerId) !== cid)
  const existing = activeStops.value.find((s) => Number(s.customerId) === cid)
  const insert = {
    id: existing?.id || null,
    customerId: cid,
    customerName: displayCustomer.value?.name || `#${cid}`,
    customerPhone: displayCustomer.value?.phone || '',
    customerAvatarPath: displayCustomer.value?.avatarPath || '',
    customerArea: displayCustomer.value?.cityArea || '',
    customerCardNo: displayCustomer.value?.cardNo || '',
    visitedToday: false,
    _isNewOrder: true,
    standingDaily: [],
    mergedForDate: orderLines.value.map((l) => ({
      productId: l.productId,
      productName: productById(l.productId)?.name || 'Product',
      qty: l.qty,
    })),
  }
  const idx = Math.max(0, Math.min(active.length, Number(activeInsertIndex.value) || 0))
  active.splice(idx, 0, insert)
  return { done, active }
})

const previewStops = computed(() => [...previewQueue.value.done, ...previewQueue.value.active])

const rollingProgress = computed(() => {
  const session = rollingDetail.value?.todaySession
  const status = session?.status || null
  const done = previewQueue.value.done.length
  const active = previewQueue.value.active.length
  const sameAsTrip =
    trip.rollingId && selectedRollingId.value && Number(trip.rollingId) === Number(selectedRollingId.value)
  return {
    status,
    inProgress: status === 'LOADED' || (sameAsTrip && trip.state === 'loaded'),
    closed: status === 'CLOSED' || (sameAsTrip && trip.state === 'closed'),
    done,
    active,
    total: done + active,
    lockName: session?.loadLockUserName || (sameAsTrip ? trip.lockUserName : null) || null,
  }
})

const progressBanner = computed(() => {
  if (!showRollingQueue.value || !rollingDetail.value) return null
  const p = rollingProgress.value
  if (p.inProgress) {
    return {
      cls: 'is-live',
      title: t('fieldOrderRollingLive'),
      detail: t('fieldOrderRollingLiveDetail', { done: p.done, open: p.active }),
    }
  }
  if (p.closed) {
    return {
      cls: 'is-closed',
      title: t('fieldOrderRollingClosed'),
      detail: t('fieldOrderRollingClosedDetail', { done: p.done }),
    }
  }
  if (p.done > 0) {
    return {
      cls: 'is-partial',
      title: t('fieldOrderRollingPartial'),
      detail: t('fieldOrderRollingPartialDetail', { done: p.done, open: p.active }),
    }
  }
  return null
})

const availableProducts = computed(() =>
  products.value.filter((p) => !orderLines.value.some((l) => Number(l.productId) === Number(p.id))),
)

const addProductLabel = computed(() =>
  orderLines.value.length ? t('fieldOrderAddAnother') : t('fieldOrderAddProduct'),
)

function productById(id) {
  return products.value.find((p) => Number(p.id) === Number(id))
}

function isLineProduct(p) {
  return orderLines.value.some((l) => Number(l.productId) === Number(p?.id))
}

function selectCustomer(c) {
  selectedCustomer.value = c
  q.value = ''
  searchFocused.value = false
  deliveryAddress.value = c.cityArea || ''
  mapLink.value = ''
  addressSuggestions.value = []
  addressSuggestOpen.value = false
  error.value = ''
  // Default: insert at top of active queue
  activeInsertIndex.value = 0
  if ((deliveryAddress.value || '').trim().length >= 2) onAddressInput()
}

function clearCustomer() {
  selectedCustomer.value = null
  q.value = ''
  deliveryAddress.value = ''
  mapLink.value = ''
  addressSuggestions.value = []
  addressSuggestOpen.value = false
}

async function fetchAddressSuggestions() {
  const text = (deliveryAddress.value || '').trim()
  if (text.length < 2) {
    addressSuggestions.value = []
    addressSuggestOpen.value = false
    return
  }
  try {
    const { data } = await http.get('/orders/address-suggestions', {
      params: {
        q: text,
        customerId: selectedCustomer.value?.id || undefined,
      },
    })
    addressSuggestions.value = Array.isArray(data) ? data : []
    addressSuggestOpen.value = addressSuggestions.value.length > 0
  } catch {
    addressSuggestions.value = []
    addressSuggestOpen.value = false
  }
}

function onAddressInput() {
  clearTimeout(addressSuggestTimer)
  addressSuggestTimer = setTimeout(fetchAddressSuggestions, 220)
}

function pickAddressSuggestion(s) {
  deliveryAddress.value = s.address || ''
  if (s.mapLink) mapLink.value = s.mapLink
  addressSuggestOpen.value = false
  addressSuggestions.value = []
}

function openPicker() {
  if (!availableProducts.value.length) return
  showPicker.value = true
}

function closePicker() {
  showPicker.value = false
}

function pickProduct(p) {
  if (!p?.id || isLineProduct(p)) return
  orderLines.value.push({ uid: `ol${++lineUid}`, productId: p.id, qty: 1 })
  error.value = ''
  if (!availableProducts.value.length) showPicker.value = false
}

function stepQty(line, delta) {
  line.qty = Math.max(1, Number(line.qty || 1) + delta)
}

function removeLine(uid) {
  orderLines.value = orderLines.value.filter((l) => l.uid !== uid)
}

function maxInsertIndex() {
  return Math.max(
    0,
    activeStops.value.filter(
      (s) => Number(s.customerId) !== Number(selectedCustomer.value?.id),
    ).length,
  )
}

function moveInsertTo(activeIdx) {
  const max = maxInsertIndex()
  activeInsertIndex.value = Math.max(0, Math.min(max, Number(activeIdx) || 0))
}

function orderGlobalIndex() {
  return previewStops.value.findIndex((s) => s._isNewOrder && !s.visitedToday)
}

/** Place this order before/after the hovered stop (live update). */
function placeOrderFromHover(targetGlobalIdx, clientY, rowEl) {
  const orderIdx = orderGlobalIndex()
  if (orderIdx < 0) return
  if (targetGlobalIdx === orderIdx) return
  const target = previewStops.value[targetGlobalIdx]
  if (!target || target.visitedToday) return

  const doneCount = previewQueue.value.done.length
  const orderActive = orderIdx - doneCount
  const targetActive = targetGlobalIdx - doneCount
  if (orderActive < 0 || targetActive < 0) return

  const rect = rowEl?.getBoundingClientRect?.()
  const before = !rect || clientY < rect.top + rect.height / 2

  // Index among active stops if this-order were removed first.
  const targetAmongOthers = orderActive < targetActive ? targetActive - 1 : targetActive
  let desired = before ? targetAmongOthers : targetAmongOthers + 1
  desired = Math.max(0, Math.min(maxInsertIndex(), desired))
  if (desired !== Number(activeInsertIndex.value)) moveInsertTo(desired)
}

function endOrderDrag() {
  draggingOrder.value = false
  dragPointerId = null
}

function onStopDragStart(e, idx) {
  const stop = previewStops.value[idx]
  if (!stop || stop.visitedToday || !stop._isNewOrder) {
    e.preventDefault()
    return
  }
  draggingOrder.value = true
  if (e.dataTransfer) {
    e.dataTransfer.effectAllowed = 'move'
    e.dataTransfer.setData('text/plain', String(idx))
  }
}

function onStopDragOver(e, idx) {
  e.preventDefault()
  if (!draggingOrder.value) return
  const target = previewStops.value[idx]
  if (!target || target.visitedToday || target._isNewOrder) {
    if (e.dataTransfer) e.dataTransfer.dropEffect = 'none'
    return
  }
  if (e.dataTransfer) e.dataTransfer.dropEffect = 'move'
  placeOrderFromHover(idx, e.clientY, e.currentTarget)
}

function onStopDrop(e) {
  e.preventDefault()
  endOrderDrag()
}

function onStopDragEnd() {
  endOrderDrag()
}

function onStopPointerDown(e, idx) {
  const stop = previewStops.value[idx]
  if (!stop || stop.visitedToday || !stop._isNewOrder) return
  if (e.pointerType === 'mouse') return
  draggingOrder.value = true
  dragPointerId = e.pointerId
  try {
    e.currentTarget?.setPointerCapture?.(e.pointerId)
  } catch {
    /* ignore */
  }
}

function onStopPointerMove(e) {
  if (!draggingOrder.value) return
  if (dragPointerId != null && e.pointerId !== dragPointerId) return
  const el = document.elementFromPoint(e.clientX, e.clientY)
  const row = el?.closest?.('[data-stop-idx]')
  if (!row) return
  const idx = Number(row.getAttribute('data-stop-idx'))
  if (Number.isNaN(idx)) return
  placeOrderFromHover(idx, e.clientY, row)
}

function onStopPointerUp(e) {
  if (!draggingOrder.value) return
  if (dragPointerId != null && e.pointerId !== dragPointerId) return
  try {
    e.currentTarget?.releasePointerCapture?.(e.pointerId)
  } catch {
    /* ignore */
  }
  endOrderDrag()
  e.preventDefault()
}

function stopPerson(s) {
  return {
    name: s.customerName || '',
    photo: s.customerAvatarPath || '',
    phone: s.customerPhone || '',
    address: s.customerArea || '',
    cardNo: s.customerCardNo || '',
  }
}

function stopLinesText(s) {
  const lines =
    rollingDetail.value?.type === 'NEW_ORDERS'
      ? s.mergedForDate
      : s.standingDaily?.length
        ? s.standingDaily
        : s.mergedForDate
  if (!lines?.length) return '—'
  return lines
    .map((l) => `${l.productName || productById(l.productId)?.name || 'Product'} ×${l.qty}`)
    .join(' · ')
}

function goBack() {
  const from = String(route.query.from || '')
  if (from === 'helper-home') router.push({ name: 'helper-home' })
  else router.push({ name: 'helper-orders' })
}

async function loadRollingsList() {
  try {
    const { data } = await http.get('/rollings')
    rollings.value = Array.isArray(data) ? data : []
  } catch {
    rollings.value = []
  }
}

async function loadRollingDetail(id) {
  rollingDetail.value = null
  activeInsertIndex.value = 0
  if (!id) return
  loadingRolling.value = true
  try {
    const { data } = await http.get(`/rollings/${id}`)
    rollingDetail.value = data
  } catch {
    rollingDetail.value = null
  } finally {
    loadingRolling.value = false
  }
}

function preferDefaultRollingId() {
  if (trip.state === 'loaded' && trip.rollingId) return Number(trip.rollingId)
  const newOrders = rollings.value.find((r) => r.type === 'NEW_ORDERS')
  return newOrders?.id ? Number(newOrders.id) : ''
}

async function onRollingChange(id) {
  selectedRollingId.value = id === '' || id == null ? '' : Number(id)
  await loadRollingDetail(selectedRollingId.value || null)
}

watch(scheduleDate, async (day, prev) => {
  if (day === prev) return
  if (!isScheduleToday.value) {
    selectedRollingId.value = ''
    rollingDetail.value = null
    activeInsertIndex.value = 0
    return
  }
  if (!selectedRollingId.value) {
    const preferred = preferDefaultRollingId()
    if (preferred) {
      selectedRollingId.value = preferred
      await loadRollingDetail(preferred)
    }
  }
})

async function save() {
  error.value = ''
  if (!selectedCustomer.value?.id) {
    error.value = t('fieldOrderNeedCustomer')
    return
  }
  if (!scheduleDate.value || scheduleDate.value < todayIsoKolkata()) {
    error.value = t('fieldOrderDateInvalid')
    return
  }
  const lines = orderLines.value
    .filter((l) => l.productId && l.qty > 0)
    .map((l) => ({ productId: l.productId, qty: l.qty }))
  if (!lines.length) {
    error.value = t('fieldOrderNeedProducts')
    return
  }

  saving.value = true
  try {
    const body = {
      customerId: selectedCustomer.value.id,
      scheduledAt: scheduleIsoFromDate(scheduleDate.value),
      deliveryAddress: deliveryAddress.value.trim() || null,
      mapLink: mapLink.value.trim() || null,
      notes: notes.value.trim() || null,
      lines,
    }
    if (isScheduleToday.value && selectedRollingId.value) {
      body.rollingId = Number(selectedRollingId.value)
      body.activeInsertIndex = Number(activeInsertIndex.value) || 0
    }
    const { data } = await http.post('/orders/field', body)
    inbox.upsertOrder(data)
    showGlassToast(t('fieldOrderSaved'), data.customerName || selectedCustomer.value.name)
    goBack()
  } catch (e) {
    error.value = apiErrorMessage(e, t('fieldOrderSaveFailed'))
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  bootLoading.value = true
  try {
    await Promise.all([
      customersStore.ensureLoaded(),
      trip.refreshFromServer().catch(() => {}),
      loadRollingsList(),
      http.get('/products', { params: { activeOnly: true } }).then((r) => {
        products.value = r.data || []
      }),
    ])
    if (isScheduleToday.value) {
      const preferred = preferDefaultRollingId()
      if (preferred) {
        selectedRollingId.value = preferred
        await loadRollingDetail(preferred)
      }
    }
  } finally {
    bootLoading.value = false
  }
})

onUnmounted(() => {
  clearTimeout(addressSuggestTimer)
})
</script>

<template>
  <div class="screen active helper-order-form">
    <div
      v-if="saving"
      class="helper-profile-busy"
      role="status"
      aria-live="polite"
      aria-busy="true"
    >
      <div class="helper-profile-busy-card">
        <span class="helper-profile-spinner" aria-hidden="true" />
        <span>{{ t('fieldOrderSaving') }}</span>
      </div>
    </div>

    <button type="button" class="back-link" @click="goBack">{{ t('orders') }}</button>
    <h2 class="screen-title">{{ t('fieldOrderTitle') }}</h2>
    <p class="helper-orders-hint">{{ t('fieldOrderHint') }}</p>
    <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>

    <FieldSkeleton v-if="bootLoading" variant="visit-boot" :count="1" />

    <template v-else>
      <section class="helper-order-block">
        <label class="plant-in-field">
          <span>{{ t('fieldOrderCustomer') }} *</span>
          <template v-if="!selectedCustomer">
            <input
              v-model="q"
              type="search"
              enterkeyhint="search"
              :placeholder="t('fieldOrderCustomerPh')"
              autocomplete="off"
              @focus="searchFocused = true"
              @blur="setTimeout(() => { searchFocused = false }, 160)"
            />
            <div v-if="searchFocused && filteredCustomers.length" class="helper-order-suggest">
              <button
                v-for="c in filteredCustomers"
                :key="c.id"
                type="button"
                class="helper-order-suggest-item"
                @mousedown.prevent="selectCustomer(c)"
              >
                <PersonAvatar
                  type="customer"
                  :name="c.name"
                  :photo="c.avatarPath"
                  :phone="c.phone"
                  :address="c.cityArea"
                  :card-no="c.cardNo"
                  size="sm"
                />
                <span class="cell-stack">
                  <strong>{{ c.name }}</strong>
                  <small class="muted">{{ [c.phone, c.cityArea].filter(Boolean).join(' · ') }}</small>
                </span>
              </button>
            </div>
          </template>
          <div v-else class="helper-order-selected">
            <PersonAvatar
              type="customer"
              :name="displayCustomer.name"
              :photo="displayCustomer.avatarPath"
              :phone="displayCustomer.phone"
              :address="displayCustomer.cityArea"
              :card-no="displayCustomer.cardNo"
              size="md"
            />
            <div class="cell-stack">
              <span class="person-cell-name-row">
                <strong>{{ displayCustomer.name }}</strong>
                <CustomerCardChip :card-no="displayCustomer.cardNo" />
              </span>
              <small class="muted">{{ displayCustomer.phone || displayCustomer.cityArea }}</small>
            </div>
            <button type="button" class="btn btn-ghost btn-sm" @click="clearCustomer">
              {{ t('fieldOrderChange') }}
            </button>
          </div>
        </label>
      </section>

      <section class="list-card field-products field-products--order helper-order-products">
        <div class="dm-head">
          <label style="margin:0">{{ t('fieldOrderProducts') }} *</label>
          <span class="dm-bill">{{ orderLines.length }}</span>
        </div>

        <div v-if="orderLines.length" class="dm-cols order-dm-cols" aria-hidden="true">
          <span class="dm-col-label dm-col-prod"><strong>{{ t('fieldOrderProductCol') }}</strong></span>
          <span class="dm-col-label"><strong>{{ t('fieldOrderQtyCol') }}</strong></span>
          <span class="dm-col-del" />
        </div>

        <div
          v-for="line in orderLines"
          :key="line.uid"
          class="dm-row field-prod-line order-prod-line"
        >
          <div class="dm-prod">
            <span class="dm-prod-media">
              <img
                class="mobile-prod-icon"
                :src="productIcon(productById(line.productId))"
                alt=""
                @error="onProductIconError"
              />
            </span>
            <span class="dm-prod-name">
              <strong>{{ productById(line.productId)?.name || '—' }}</strong>
              <small class="muted">₹{{ productById(line.productId)?.defaultRate ?? 0 }}</small>
            </span>
          </div>
          <div class="stepper" :aria-label="`${productById(line.productId)?.name || 'Product'} qty`">
            <button type="button" aria-label="Decrease qty" @click="stepQty(line, -1)">−</button>
            <strong class="stepper-val">{{ line.qty }}</strong>
            <button type="button" aria-label="Increase qty" @click="stepQty(line, 1)">+</button>
          </div>
          <button
            type="button"
            class="line-remove"
            title="Remove"
            :aria-label="`Remove ${productById(line.productId)?.name || 'product'}`"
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

        <p v-if="!orderLines.length" class="muted add-bill-empty">{{ t('noProductsYet') }}</p>

        <button
          v-if="availableProducts.length"
          type="button"
          class="btn btn-ghost btn-sm add-prod-btn"
          @click="openPicker"
        >
          {{ addProductLabel }}
        </button>
      </section>

      <section class="helper-order-block">
        <label class="plant-in-field helper-order-address-field">
          <span>{{ t('fieldOrderAddress') }}</span>
          <input
            v-model="deliveryAddress"
            type="text"
            :placeholder="t('fieldOrderAddressPh')"
            autocomplete="off"
            @input="onAddressInput"
            @focus="onAddressInput"
            @blur="setTimeout(() => { addressSuggestOpen = false }, 180)"
          />
          <div
            v-if="addressSuggestOpen && addressSuggestions.length"
            class="helper-order-address-suggest"
            role="listbox"
          >
            <button
              v-for="(s, i) in addressSuggestions"
              :key="`${s.address}-${i}`"
              type="button"
              class="helper-order-address-suggest-item"
              role="option"
              @mousedown.prevent="pickAddressSuggestion(s)"
            >
              <strong>{{ s.address }}</strong>
              <small v-if="s.mapLink" class="muted">{{ t('fieldOrderMapSaved') }}</small>
            </button>
          </div>
          <p class="muted helper-order-field-hint">{{ t('fieldOrderAddressHint') }}</p>
        </label>
        <label class="plant-in-field">
          <span>{{ t('fieldOrderMapLink') }}</span>
          <input
            v-model="mapLink"
            type="url"
            inputmode="url"
            :placeholder="t('fieldOrderMapLinkPh')"
            autocomplete="off"
          />
        </label>
        <label class="plant-in-field">
          <span>{{ t('fieldOrderNotes') }}</span>
          <input v-model="notes" type="text" :placeholder="t('fieldOrderNotesPh')" />
        </label>
      </section>

      <section class="helper-order-block helper-order-schedule">
        <label class="plant-in-field">
          <span>{{ t('fieldOrderDate') }} *</span>
          <IosDateField
            v-model="scheduleDate"
            :aria-label="t('fieldOrderDate')"
            :placeholder="t('fieldOrderDatePh')"
          />
          <p class="muted helper-order-field-hint">{{ t('fieldOrderDateHint') }}</p>
        </label>

        <template v-if="isScheduleToday">
          <label class="plant-in-field">
            <span>{{ t('fieldOrderRolling') }}</span>
            <IosSelectField
              :model-value="selectedRollingId"
              :options="rollingOptions"
              searchable
              :placeholder="t('fieldOrderRollingPh')"
              :aria-label="t('fieldOrderRolling')"
              @update:model-value="onRollingChange"
            />
            <p class="muted helper-order-field-hint">{{ t('fieldOrderRollingHint') }}</p>
          </label>
        </template>
        <p v-else class="muted helper-order-future-hint">{{ t('fieldOrderFutureNoRolling') }}</p>
      </section>

      <p v-if="isScheduleToday && loadingRolling" class="muted helper-order-no-rolling">
        {{ t('fieldOrderRollingLoading') }}
      </p>

      <section v-else-if="showRollingQueue" class="helper-order-block helper-order-queue">
        <div
          v-if="progressBanner"
          class="assign-progress-banner"
          :class="progressBanner.cls"
          role="status"
        >
          <div class="assign-progress-copy">
            <strong>{{ progressBanner.title }}</strong>
            <span>{{ progressBanner.detail }}</span>
          </div>
          <span class="assign-progress-pills">
            <span class="assign-pill">{{ rollingProgress.done }} {{ t('fieldOrderDone') }}</span>
            <span class="assign-pill is-open">{{ rollingProgress.active }} {{ t('fieldOrderOpen') }}</span>
          </span>
        </div>

        <div class="assign-queue-head">
          <div>
            <h3>{{ t('fieldOrderPriority') }}</h3>
            <p class="muted">
              {{
                t('fieldOrderPriorityHint', {
                  name: rollingDetail?.name || trip.rollingName || 'Rolling',
                })
              }}
            </p>
          </div>
          <span v-if="previewStops.length" class="assign-queue-count">
            {{ rollingProgress.active }} {{ t('fieldOrderOpen') }} / {{ rollingProgress.total }}
          </span>
        </div>

        <div
          class="helper-order-stop-list"
          :class="{ 'is-reordering': draggingOrder }"
        >
          <div
            v-for="(s, idx) in previewStops"
            :key="s._isNewOrder ? 'this-order' : `s-${s.id || s.customerId}`"
            class="helper-order-stop-row"
            :data-stop-idx="idx"
            :class="{
              'is-done': s.visitedToday,
              'is-order-stop': s._isNewOrder && !s.visitedToday,
              'is-dragging': draggingOrder && s._isNewOrder && !s.visitedToday,
            }"
            :draggable="!!(s._isNewOrder && !s.visitedToday)"
            :aria-disabled="s.visitedToday ? 'true' : undefined"
            @dragstart="onStopDragStart($event, idx)"
            @dragover="onStopDragOver($event, idx)"
            @drop="onStopDrop"
            @dragend="onStopDragEnd"
            @pointerdown="onStopPointerDown($event, idx)"
            @pointermove="onStopPointerMove"
            @pointerup="onStopPointerUp"
            @pointercancel="endOrderDrag"
          >
            <span class="helper-order-stop-num">
              <span
                v-if="s._isNewOrder && !s.visitedToday"
                class="assign-drag-handle"
                :title="t('fieldOrderDrag')"
                aria-hidden="true"
              >
                <svg viewBox="0 0 16 16" width="14" height="14">
                  <circle cx="5" cy="4" r="1.2" fill="currentColor" />
                  <circle cx="11" cy="4" r="1.2" fill="currentColor" />
                  <circle cx="5" cy="8" r="1.2" fill="currentColor" />
                  <circle cx="11" cy="8" r="1.2" fill="currentColor" />
                  <circle cx="5" cy="12" r="1.2" fill="currentColor" />
                  <circle cx="11" cy="12" r="1.2" fill="currentColor" />
                </svg>
              </span>
              <span>{{ idx + 1 }}</span>
            </span>
            <div class="helper-order-stop-main">
              <span class="person-cell">
                <PersonAvatar type="customer" v-bind="stopPerson(s)" size="sm" />
                <span class="cell-stack">
                  <span class="person-cell-name-row">
                    <strong>{{ s.customerName || `#${s.customerId}` }}</strong>
                    <CustomerCardChip :card-no="s.customerCardNo" />
                    <span v-if="s.visitedToday" class="assign-done-badge">{{ t('fieldOrderDoneToday') }}</span>
                    <span v-else-if="s._isNewOrder" class="assign-this-order">{{ t('fieldOrderThisOrder') }}</span>
                  </span>
                  <small v-if="s.customerArea || s.customerPhone" class="muted">
                    {{ [s.customerArea, s.customerPhone].filter(Boolean).join(' · ') }}
                  </small>
                  <small class="helper-order-stop-prods">{{ stopLinesText(s) }}</small>
                </span>
              </span>
            </div>
            <div class="helper-order-stop-actions">
              <span v-if="s.visitedToday" class="assign-locked muted">{{ t('fieldOrderLocked') }}</span>
            </div>
          </div>
          <p v-if="!previewStops.length" class="muted helper-order-queue-empty">
            {{ t('fieldOrderEmptyQueue') }}
          </p>
        </div>
      </section>
      <p
        v-else-if="isScheduleToday && !selectedRollingId"
        class="muted helper-order-no-rolling"
      >
        {{ t('fieldOrderNoRolling') }}
      </p>

      <div class="sticky-cta">
        <button type="button" class="full-btn" :disabled="saving" @click="save">
          {{ saving ? t('fieldOrderSaving') : t('fieldOrderSave') }}
        </button>
      </div>
    </template>

    <div v-if="showPicker" class="field-picker-sheet" @click.self="closePicker">
      <div class="field-picker-panel" role="dialog" aria-modal="true" :aria-label="t('selectProducts')">
        <div class="bottom-sheet-handle" />
        <div class="prod-picker-head">
          <p class="prod-picker-label">{{ t('selectProducts') }}</p>
          <span class="prod-picker-count">{{ orderLines.length }} on order</span>
        </div>
        <div class="field-picker-grid">
          <button
            v-for="p in products"
            :key="p.id"
            type="button"
            class="field-pick"
            :class="{
              'is-selected': isLineProduct(p),
              'is-used': isLineProduct(p),
            }"
            :disabled="isLineProduct(p)"
            @click="pickProduct(p)"
          >
            <img :src="productIcon(p)" alt="" @error="onProductIconError" />
            <strong>{{ p.name }}</strong>
            <span>₹{{ p.defaultRate ?? 0 }}</span>
          </button>
          <p
            v-if="!products.length"
            class="muted"
            style="grid-column: 1 / -1; text-align: center; margin: 0.75rem 0"
          >
            {{ t('noProductsYet') }}
          </p>
        </div>
        <div class="prod-picker-actions">
          <button type="button" class="btn btn-primary" @click="closePicker">{{ t('done') }}</button>
        </div>
      </div>
    </div>
  </div>
</template>
