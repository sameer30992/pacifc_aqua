<script setup>
import { computed, reactive, ref, watch } from 'vue'
import http from '@/api/http'
import CustomerCardChip from '@/components/CustomerCardChip.vue'
import HelperSuggestField from '@/components/HelperSuggestField.vue'
import IosDateField from '@/components/IosDateField.vue'
import IosSelectField from '@/components/IosSelectField.vue'
import PersonAvatar from '@/components/PersonAvatar.vue'
import ProductQtyPills from '@/components/ProductQtyPills.vue'
import { apiErrorMessage } from '@/utils/apiError'
import { useCustomersStore } from '@/stores/customers'
import { useHelpersStore } from '@/stores/helpers'

const props = defineProps({
  open: { type: Boolean, default: false },
  /** null = create new rolling */
  rollingId: { type: [Number, String], default: null },
})

const emit = defineEmits(['close', 'saved'])

const customersStore = useCustomersStore()
const helpersStore = useHelpersStore()

const loading = ref(false)
const saving = ref(false)
const error = ref('')
const addCustomerId = ref(null)
const dragFrom = ref(null)
const dragOver = ref(null)

const form = reactive({
  id: null,
  name: '',
  type: 'STANDARD_DAILY',
  repeatDaily: true,
  forDate: todayKey(),
  active: true,
  driverUserId: null,
  helperUserId: null,
  stops: [],
})

const fieldStaff = computed(() =>
  (helpersStore.list || []).filter((h) => !h.role || h.role === 'HELPER'),
)

const isNewOrders = computed(() => form.type === 'NEW_ORDERS')

const title = computed(() => {
  if (!form.id) return isNewOrders.value ? 'New Orders Rolling' : 'New Rolling'
  return `Edit · ${form.name?.trim() || 'Rolling'}`
})

const availableCustomers = computed(() => {
  const taken = new Set(form.stops.map((s) => Number(s.customerId)))
  return (customersStore.list || []).filter((c) => !taken.has(Number(c.id)))
})

const typeOptions = [
  { value: 'STANDARD_DAILY', label: 'Standard Daily Rolling' },
  { value: 'NEW_ORDERS', label: 'New Orders Rolling' },
]

const helperCandidates = computed(() =>
  fieldStaff.value.filter((h) => Number(h.id) !== Number(form.driverUserId)),
)

const customerOptions = computed(() =>
  availableCustomers.value.map((c) => ({
    value: c.id,
    label: c.name || `#${c.id}`,
    sub: [c.phone, c.cityArea].filter(Boolean).join(' · '),
    photo: c.avatarPath,
    kind: 'customer',
  })),
)

function todayKey() {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(new Date())
}

function typeLabel(type) {
  return type === 'NEW_ORDERS' ? 'New Orders' : 'Standard Daily'
}

function typeBadge(type) {
  return type === 'NEW_ORDERS' ? 'badge-partial' : 'badge-paid'
}

function mergeDeltaLines(stop) {
  const standing = new Map(
    (stop.standingDaily || []).map((l) => [Number(l.productId), Number(l.qty) || 0]),
  )
  const extras = []
  for (const l of stop.mergedForDate || []) {
    const base = standing.get(Number(l.productId)) || 0
    const qty = Number(l.qty) || 0
    if (qty > base) {
      extras.push({
        productId: l.productId,
        productName: l.productName,
        qty: qty - base,
      })
    } else if (!standing.has(Number(l.productId)) && qty > 0) {
      extras.push({
        productId: l.productId,
        productName: l.productName,
        qty,
      })
    }
  }
  return extras
}

function setDriverId(v) {
  form.driverUserId = v === '' || v == null ? null : Number(v)
  if (form.helperUserId != null && Number(form.helperUserId) === Number(form.driverUserId)) {
    form.helperUserId = null
  }
}

function setHelperId(v) {
  form.helperUserId = v === '' || v == null ? null : Number(v)
}

function onPickCustomer(v) {
  const id = v === '' || v == null ? null : Number(v)
  addCustomerId.value = null
  if (!id) return
  void addStop(id)
}

function fillFormFromDetail(data) {
  form.id = data.id
  form.name = data.name || ''
  form.type = data.type || 'STANDARD_DAILY'
  form.repeatDaily = (data.type || 'STANDARD_DAILY') === 'STANDARD_DAILY'
  form.forDate = data.forDate || todayKey()
  form.active = data.active !== false
  form.driverUserId = data.crew?.driverUserId || null
  form.helperUserId = data.crew?.helperUserId || null
  form.stops = (data.stops || []).map((s) => enrichStopCustomer({ ...s }))
  addCustomerId.value = null
}

function resetForm(kind = 'STANDARD_DAILY') {
  form.id = null
  form.name = ''
  form.type = kind
  form.repeatDaily = kind === 'STANDARD_DAILY'
  form.forDate = todayKey()
  form.active = true
  form.driverUserId = fieldStaff.value[0]?.id || null
  form.helperUserId = null
  form.stops = []
  addCustomerId.value = null
  error.value = ''
}

async function bootstrap() {
  error.value = ''
  loading.value = true
  try {
    await Promise.all([helpersStore.ensureLoaded({ force: true }), customersStore.ensureLoaded()])
    if (props.rollingId) {
      const { data } = await http.get(`/rollings/${props.rollingId}`)
      fillFormFromDetail(data)
    } else {
      resetForm('STANDARD_DAILY')
    }
  } catch (e) {
    error.value = apiErrorMessage(e, 'Failed to open rolling')
  } finally {
    loading.value = false
  }
}

function close() {
  emit('close')
}

function removeStop(idx) {
  form.stops = form.stops.filter((_, i) => i !== idx)
}

function onStopDragStart(e, idx) {
  dragFrom.value = idx
  dragOver.value = idx
  if (e.dataTransfer) {
    e.dataTransfer.effectAllowed = 'move'
    e.dataTransfer.setData('text/plain', String(idx))
  }
}

function onStopDragOver(e, idx) {
  e.preventDefault()
  if (e.dataTransfer) e.dataTransfer.dropEffect = 'move'
  if (dragFrom.value == null || dragFrom.value === idx) return
  dragOver.value = idx
}

function onStopDrop(e, idx) {
  e.preventDefault()
  const from = dragFrom.value
  dragFrom.value = null
  dragOver.value = null
  if (from == null || from === idx) return
  if (from < 0 || from >= form.stops.length || idx < 0 || idx >= form.stops.length) return
  const copy = form.stops.slice()
  const [item] = copy.splice(from, 1)
  copy.splice(idx, 0, item)
  form.stops = copy
}

function onStopDragEnd() {
  dragFrom.value = null
  dragOver.value = null
}

function enrichStopCustomer(stop) {
  const c = customersStore.byId(stop.customerId)
  return {
    ...stop,
    customerName: stop.customerName || c?.name || `#${stop.customerId}`,
    customerPhone: stop.customerPhone || c?.phone || '',
    customerAvatarPath: stop.customerAvatarPath || c?.avatarPath || '',
    customerArea: stop.customerArea || c?.cityArea || '',
    customerCardNo: stop.customerCardNo || c?.cardNo || '',
  }
}

function stopPerson(stop) {
  const enriched = enrichStopCustomer(stop)
  return {
    name: enriched.customerName || '',
    photo: enriched.customerAvatarPath || '',
    phone: enriched.customerPhone || '',
    address: enriched.customerArea || '',
    cardNo: enriched.customerCardNo || '',
  }
}

async function loadCustomerLinePreview(customerId) {
  let standingDaily = []
  let mergedForDate = []
  try {
    const { data } = await http.get(`/rollings/customers/${customerId}/daily-lines`)
    standingDaily = Array.isArray(data) ? data : []
  } catch {
    standingDaily = []
  }
  // Today merge = standing + pending/delayed orders (same as backend effectiveProducts)
  try {
    const day = todayKey()
    const { data: orders } = await http.get('/orders', {
      params: { from: day, to: day, customerId },
    })
    const items = Array.isArray(orders) ? orders : []
    const qty = new Map()
    const names = new Map()
    for (const l of standingDaily) {
      const pid = Number(l.productId)
      qty.set(pid, (qty.get(pid) || 0) + (Number(l.qty) || 0))
      if (l.productName) names.set(pid, l.productName)
    }
    for (const o of items) {
      const st = String(o.status || '').toUpperCase()
      if (st && st !== 'PENDING' && st !== 'DELAYED') continue
      for (const l of o.lines || []) {
        const pid = Number(l.productId)
        if (!pid) continue
        qty.set(pid, (qty.get(pid) || 0) + (Number(l.qty) || 0))
        if (l.productName) names.set(pid, l.productName)
      }
    }
    mergedForDate = [...qty.entries()].map(([productId, q]) => ({
      productId,
      productName: names.get(productId) || `#${productId}`,
      qty: q,
    }))
  } catch {
    mergedForDate = standingDaily.slice()
  }
  return { standingDaily, mergedForDate }
}

async function addStop(customerId) {
  const id = Number(customerId)
  if (!id) return
  if (form.stops.some((s) => Number(s.customerId) === id)) {
    error.value = 'Customer already in queue'
    addCustomerId.value = null
    return
  }
  const c = customersStore.byId(id)
  // Optimistic row, then fill standing daily / today merge from API
  const row = {
    id: null,
    customerId: id,
    customerName: c?.name || `#${id}`,
    customerPhone: c?.phone || '',
    customerAvatarPath: c?.avatarPath || '',
    customerArea: c?.cityArea || '',
    customerCardNo: c?.cardNo || '',
    sortOrder: form.stops.length,
    standingDaily: [],
    mergedForDate: [],
    visitedToday: false,
  }
  form.stops = [...form.stops, row]
  addCustomerId.value = null
  error.value = ''
  const preview = await loadCustomerLinePreview(id)
  row.standingDaily = preview.standingDaily
  row.mergedForDate = preview.mergedForDate
}

/** Backfill standing daily for stops that were added before lines were loaded. */
async function hydrateMissingStopLines() {
  const targets = form.stops.filter((s) => !(s.standingDaily || []).length)
  if (!targets.length) return
  await Promise.all(
    targets.map(async (s) => {
      const preview = await loadCustomerLinePreview(s.customerId)
      s.standingDaily = preview.standingDaily
      s.mergedForDate = preview.mergedForDate
    }),
  )
}

async function refreshLeftovers() {
  if (!form.id) return
  saving.value = true
  error.value = ''
  try {
    const { data } = await http.post(`/rollings/${form.id}/refresh-leftover-orders`)
    form.stops = (data.stops || []).map((s) => ({ ...s }))
  } catch (e) {
    error.value = apiErrorMessage(e, 'Failed to refresh leftover orders')
  } finally {
    saving.value = false
  }
}

async function save() {
  error.value = ''
  const name = form.name.trim()
  if (!name) {
    error.value = 'Rolling name is required'
    return
  }
  if (!form.driverUserId) {
    error.value = 'Driver is required'
    return
  }
  if (form.helperUserId && Number(form.helperUserId) === Number(form.driverUserId)) {
    error.value = 'Helper must be different from driver'
    return
  }
  saving.value = true
  try {
    const { data: existing } = await http.get('/rollings')
    const taken = (Array.isArray(existing) ? existing : []).some(
      (r) =>
        String(r.name || '')
          .trim()
          .toLowerCase() === name.toLowerCase() &&
        Number(r.id) !== Number(form.id),
    )
    if (taken) {
      error.value = 'Rolling name already in use'
      saving.value = false
      return
    }
    const body = {
      name,
      type: form.type,
      repeatDaily: form.type === 'STANDARD_DAILY',
      forDate: form.type === 'NEW_ORDERS' ? form.forDate || todayKey() : null,
      active: form.active,
      crew: {
        driverUserId: Number(form.driverUserId),
        helperUserId: form.helperUserId ? Number(form.helperUserId) : null,
      },
      stops: form.stops.map((s, i) => ({ customerId: Number(s.customerId), sortOrder: i })),
    }
    if (!form.id && form.type === 'NEW_ORDERS') {
      delete body.stops
    }
    let data
    if (form.id) {
      ;({ data } = await http.put(`/rollings/${form.id}`, body))
    } else {
      ;({ data } = await http.post('/rollings', body))
    }
    emit('saved', data)
  } catch (e) {
    error.value = apiErrorMessage(e, 'Failed to save rolling')
  } finally {
    saving.value = false
  }
}

watch(
  () => form.type,
  (type) => {
    form.repeatDaily = type === 'STANDARD_DAILY'
  },
)

watch(
  () => [props.open, props.rollingId],
  ([open]) => {
    if (open) bootstrap()
  },
)

watch(
  () => form.stops.map((s) => s.customerId).join(','),
  () => {
    if (!props.open || !form.stops.length) return
    void hydrateMissingStopLines()
  },
)
</script>

<template>
  <Teleport to="body">
    <div v-if="open" class="bill-modal rolling-form-modal">
      <div class="bill-modal-backdrop" @click="close" />
      <div
        class="bill-modal-panel rolling-form-panel"
        role="dialog"
        aria-modal="true"
        aria-labelledby="rollingFormTitle"
      >
        <div class="rolling-form-head">
          <div class="rolling-form-head-copy">
            <h3 id="rollingFormTitle">{{ title }}</h3>
            <p class="muted rolling-form-sub">
              <template v-if="isNewOrders">Auto leftover orders · driver required</template>
              <template v-else>Fixed queue · repeats daily · driver required</template>
            </p>
          </div>
          <button type="button" class="modal-close-btn" aria-label="Close" @click="close">×</button>
        </div>

        <div class="rolling-form-body">
          <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
          <p v-else-if="loading" class="muted rolling-form-loading">Loading…</p>

          <template v-if="!loading">
            <div class="form-grid two rolling-fields">
              <div class="form-field">
                <label for="rollingName">Rolling name <span class="req">*</span></label>
                <input
                  id="rollingName"
                  v-model="form.name"
                  type="text"
                  maxlength="120"
                  placeholder="e.g. North"
                  autocomplete="off"
                />
              </div>
              <div class="form-field">
                <label>Type</label>
                <IosSelectField
                  v-if="!form.id"
                  v-model="form.type"
                  :options="typeOptions"
                  aria-label="Rolling type"
                  placeholder="Select type"
                />
                <div v-else class="rolling-type-locked">
                  <span class="badge" :class="typeBadge(form.type)">{{ typeLabel(form.type) }}</span>
                </div>
              </div>
              <div class="form-field">
                <label>Driver <span class="req">*</span></label>
                <HelperSuggestField
                  :model-value="form.driverUserId ?? ''"
                  :helpers="fieldStaff"
                  :include-all="false"
                  placeholder="Select field staff"
                  aria-label="Driver"
                  wrap-class="rolling-suggest-wrap"
                  @update:model-value="setDriverId"
                />
              </div>
              <div class="form-field">
                <label>Helper <span class="muted">optional</span></label>
                <HelperSuggestField
                  :model-value="form.helperUserId ?? ''"
                  :helpers="helperCandidates"
                  :include-all="true"
                  all-label="None · driver alone"
                  placeholder="None · driver alone"
                  aria-label="Helper"
                  wrap-class="rolling-suggest-wrap"
                  @update:model-value="setHelperId"
                />
              </div>
              <div v-if="isNewOrders" class="form-field">
                <label>For date</label>
                <IosDateField v-model="form.forDate" aria-label="For date" placeholder="Select date" />
              </div>
            </div>

            <section class="rolling-queue">
              <div class="rolling-queue-head">
                <div>
                  <h4>{{ isNewOrders ? 'Leftover order queue' : 'Customer queue' }}</h4>
                  <p class="muted">
                    <template v-if="isNewOrders">
                      Auto from leftover orders not on any Standard Daily · drag rows to reorder
                    </template>
                    <template v-else>
                      Drag rows to set delivery order · day orders for these customers auto-merge
                    </template>
                  </p>
                </div>
                <span v-if="form.stops.length" class="rolling-queue-count">{{ form.stops.length }} stops</span>
              </div>

              <div class="rolling-queue-toolbar">
                <template v-if="!isNewOrders">
                  <IosSelectField
                    class="rolling-add-select"
                    :model-value="addCustomerId ?? ''"
                    :options="customerOptions"
                    searchable
                    placeholder="Add customer…"
                    aria-label="Add customer"
                    @update:model-value="onPickCustomer"
                  />
                </template>
                <button
                  v-if="isNewOrders && form.id"
                  type="button"
                  class="btn btn-ghost"
                  :disabled="saving"
                  @click="refreshLeftovers"
                >
                  ↻ Refresh leftovers
                </button>
              </div>

              <div class="table-wrap rolling-queue-table">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th class="rolling-col-num">#</th>
                      <th>Customer</th>
                      <th>{{ isNewOrders ? 'Products' : 'Standing daily' }}</th>
                      <th v-if="!isNewOrders">Today merge</th>
                      <th class="rolling-col-actions"></th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-if="!form.stops.length">
                      <td :colspan="isNewOrders ? 4 : 5" class="muted rolling-empty">
                        {{
                          isNewOrders
                            ? 'Save to auto-fill leftover orders, then refresh if needed'
                            : 'Add customers above to build the delivery queue'
                        }}
                      </td>
                    </tr>
                    <tr
                      v-for="(s, idx) in form.stops"
                      :key="s.id || `c-${s.customerId}`"
                      class="rolling-stop-row"
                      :class="{
                        'is-dragging': dragFrom === idx,
                        'is-drag-over': dragOver === idx && dragFrom !== idx,
                      }"
                      draggable="true"
                      @dragstart="onStopDragStart($event, idx)"
                      @dragover="onStopDragOver($event, idx)"
                      @drop="onStopDrop($event, idx)"
                      @dragend="onStopDragEnd"
                    >
                      <td class="rolling-col-num">
                        <span class="rolling-num-cell">
                          <span class="rolling-drag-handle" title="Drag to reorder" aria-hidden="true">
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
                      </td>
                      <td>
                        <span class="person-cell">
                          <PersonAvatar
                            type="customer"
                            v-bind="stopPerson(s)"
                            :detail-to="{ name: 'billing', query: { customerId: s.customerId } }"
                            detail-label="Open billing"
                            size="sm"
                          />
                          <span class="cell-stack">
                            <span class="person-cell-name-row">
                              <strong>{{ s.customerName || `#${s.customerId}` }}</strong>
                              <CustomerCardChip :card-no="s.customerCardNo" />
                            </span>
                            <small v-if="s.customerArea || s.customerPhone" class="muted">
                              {{ [s.customerArea, s.customerPhone].filter(Boolean).join(' · ') }}
                            </small>
                          </span>
                        </span>
                      </td>
                      <td>
                        <ProductQtyPills
                          :lines="isNewOrders ? s.mergedForDate : s.standingDaily"
                          tip
                        />
                      </td>
                      <td v-if="!isNewOrders">
                        <span v-if="mergeDeltaLines(s).length" class="rolling-merge-row">
                          <span class="rolling-merge-plus" aria-hidden="true">＋</span>
                          <ProductQtyPills :lines="mergeDeltaLines(s)" tip />
                        </span>
                        <span v-else class="muted">—</span>
                      </td>
                      <td class="rolling-col-actions">
                        <div class="rolling-stop-actions">
                          <button
                            type="button"
                            class="btn btn-ghost btn-sm"
                            title="Remove"
                            @click="removeStop(idx)"
                          >
                            ✕
                          </button>
                        </div>
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>

              <div class="form-actions rolling-save-bar">
                <button type="button" class="btn btn-ghost" :disabled="saving" @click="close">Cancel</button>
                <button type="button" class="btn btn-primary" :disabled="saving" @click="save">
                  {{ saving ? 'Saving…' : 'Save rolling' }}
                </button>
              </div>
            </section>
          </template>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<style scoped>
.rolling-form-panel {
  width: min(720px, 96vw);
  max-height: min(92vh, 92dvh);
  padding: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  background: #fff;
  border: 1px solid rgba(124, 108, 240, 0.14);
  box-shadow: 0 28px 64px rgba(76, 58, 160, 0.28);
  -webkit-backdrop-filter: none;
  backdrop-filter: none;
}

.rolling-form-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem;
  flex-shrink: 0;
  padding: 0.9rem 1rem 0.75rem;
  border-bottom: 1px solid rgba(124, 108, 240, 0.12);
  background: #fff;
}

.rolling-form-head-copy {
  min-width: 0;
}

.rolling-form-head h3 {
  margin: 0;
  font-size: 1.05rem;
  font-weight: 800;
  color: var(--ink, #1e1a2e);
  line-height: 1.25;
}

.rolling-form-sub {
  margin: 0.28rem 0 0;
  font-size: 0.75rem;
  line-height: 1.35;
}

.rolling-form-head .modal-close-btn {
  margin-top: 0.05rem;
}

.rolling-form-body {
  margin: 0;
  padding: 0.85rem 1rem 1rem;
  overflow: auto;
  min-height: 0;
  flex: 1;
  border: 0;
  border-radius: 0;
  box-shadow: none;
  background: #fff;
  -webkit-backdrop-filter: none;
  backdrop-filter: none;
}

.rolling-form-loading {
  margin: 0.35rem 0 0.75rem;
}

.rolling-sub {
  display: block;
  margin-top: 0.15rem;
  color: var(--muted);
  font-size: 0.72rem;
  font-weight: 500;
}

.rolling-empty {
  text-align: center;
  padding: 1.1rem 0.75rem !important;
}

.rolling-fields {
  margin-top: 0.15rem;
}

.rolling-queue {
  margin-top: 1rem;
  padding-top: 0.85rem;
  border-top: 1px solid rgba(30, 41, 59, 0.08);
}

.rolling-queue-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem;
  margin-bottom: 0.55rem;
}

.rolling-queue-head h4 {
  margin: 0;
  font-size: 0.92rem;
  font-weight: 750;
  letter-spacing: -0.01em;
}

.rolling-queue-head .muted {
  margin: 0.2rem 0 0;
  font-size: 0.75rem;
  max-width: 42rem;
}

.rolling-queue-count {
  flex-shrink: 0;
  margin-top: 0.15rem;
  font-size: 0.72rem;
  font-weight: 700;
  color: var(--muted);
  padding: 0.2rem 0.5rem;
  border-radius: 999px;
  background: rgba(30, 41, 59, 0.06);
}

.rolling-queue-table {
  margin: 0;
}

.rolling-col-num {
  width: 3.6rem;
  color: var(--muted);
  vertical-align: middle;
}

.rolling-col-num .rolling-num-cell {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
}

.rolling-drag-handle {
  display: inline-grid;
  place-items: center;
  color: #9b92b8;
  cursor: grab;
  flex-shrink: 0;
}

.rolling-drag-handle:active {
  cursor: grabbing;
}

.rolling-stop-row {
  cursor: grab;
}

.rolling-stop-row.is-dragging {
  opacity: 0.45;
  cursor: grabbing;
}

.rolling-stop-row.is-drag-over td {
  box-shadow: inset 0 2px 0 0 var(--primary, #7c6cf0);
  background: rgba(124, 108, 240, 0.06);
}

.rolling-col-actions {
  width: 1%;
  white-space: nowrap;
  text-align: right;
}

.person-cell {
  display: inline-flex;
  align-items: flex-start;
  gap: 0.45rem;
  min-width: 0;
  max-width: 16rem;
}

.person-cell .cell-stack {
  min-width: 0;
  overflow: hidden;
}

.person-cell .cell-stack strong,
.person-cell .cell-stack small {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rolling-merge-row {
  display: inline-flex;
  align-items: center;
  gap: 0.25rem;
  min-width: 0;
}

.rolling-merge-plus {
  flex-shrink: 0;
  font-weight: 800;
  color: var(--primary, #7c6cf0);
}

.rolling-merge {
  color: var(--ink);
  font-weight: 600;
  font-size: 0.82rem;
}

.rolling-stop-actions {
  display: inline-flex;
  gap: 0.2rem;
  justify-content: flex-end;
}

.rolling-queue-toolbar {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  flex-wrap: wrap;
  margin: 0 0 0.75rem;
}

.rolling-add-select {
  min-width: min(16rem, 70vw);
  width: min(16rem, 70vw);
}

.rolling-save-bar {
  margin-top: 0.85rem;
}

.rolling-save-bar .btn-primary {
  color: #fff;
  background: linear-gradient(135deg, var(--primary, #7c6cf0), #8b7cf5);
  border-color: transparent;
  box-shadow: 0 8px 18px rgba(124, 108, 240, 0.28);
  text-shadow: none;
  -webkit-backdrop-filter: none;
  backdrop-filter: none;
  min-width: 8.5rem;
}

.rolling-save-bar .btn-primary:hover {
  color: #fff;
  filter: brightness(1.04);
  background: linear-gradient(135deg, var(--primary, #7c6cf0), #8b7cf5);
  border-color: transparent;
}

.rolling-type-locked {
  display: flex;
  align-items: center;
  min-height: var(--control-h, 2.5rem);
}

.rolling-suggest-wrap {
  width: 100%;
}

.rolling-suggest-wrap :deep(.helper-suggest-field),
.rolling-fields :deep(.ios-select) {
  width: 100%;
}

@media (max-width: 700px) {
  .rolling-save-bar .btn {
    flex: 1;
  }
}
</style>
