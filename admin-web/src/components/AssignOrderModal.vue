<script setup>
import { computed, reactive, ref, watch } from 'vue'
import http from '@/api/http'
import CustomerCardChip from '@/components/CustomerCardChip.vue'
import HelperSuggestField from '@/components/HelperSuggestField.vue'
import IosSelectField from '@/components/IosSelectField.vue'
import PersonAvatar from '@/components/PersonAvatar.vue'
import { apiErrorMessage } from '@/utils/apiError'
import { useCustomersStore } from '@/stores/customers'
import { useHelpersStore } from '@/stores/helpers'

const props = defineProps({
  open: { type: Boolean, default: false },
  order: { type: Object, default: null },
})

const emit = defineEmits(['close', 'saved'])

const customersStore = useCustomersStore()
const helpersStore = useHelpersStore()

const loading = ref(false)
const loadingRolling = ref(false)
const saving = ref(false)
const error = ref('')
const rollings = ref([])
const selectedRollingId = ref('')
const rollingDetail = ref(null)
const stops = ref([])
const dragFrom = ref(null)
const dragOver = ref(null)

const crew = reactive({
  driverUserId: null,
  helperUserId: null,
})

const fieldStaff = computed(() =>
  (helpersStore.list || []).filter((h) => !h.role || h.role === 'HELPER'),
)

const helperCandidates = computed(() =>
  fieldStaff.value.filter((h) => Number(h.id) !== Number(crew.driverUserId)),
)

const rollingOptions = computed(() =>
  (rollings.value || []).map((r) => {
    const progressBits = []
    if (r.sessionStatus === 'LOADED') progressBits.push('In progress')
    else if (r.sessionStatus === 'CLOSED') progressBits.push('Closed today')
    if (r.doneToday != null && r.pendingToday != null) {
      progressBits.push(`${r.doneToday} done · ${r.pendingToday} open`)
    } else if (r.stopCount != null) {
      progressBits.push(`${r.stopCount} stops`)
    }
    return {
      value: r.id,
      label: r.name || `Rolling #${r.id}`,
      sub: [
        r.type === 'NEW_ORDERS' ? 'New Orders' : 'Standard Daily',
        ...progressBits,
        r.crew?.driverName ? `Driver · ${r.crew.driverName}` : null,
      ]
        .filter(Boolean)
        .join(' · '),
    }
  }),
)

const doneStops = computed(() => stops.value.filter((s) => !!s.visitedToday))
const activeStops = computed(() => stops.value.filter((s) => !s.visitedToday))

const rollingProgress = computed(() => {
  const session = rollingDetail.value?.todaySession
  const status = session?.status || null
  const done = doneStops.value.length
  const active = activeStops.value.length
  const total = stops.value.length
  return {
    status,
    inProgress: status === 'LOADED',
    closed: status === 'CLOSED',
    done,
    active,
    total,
    lockName: session?.loadLockUserName || null,
    startedAt: session?.startedAt || null,
  }
})

const progressBanner = computed(() => {
  const p = rollingProgress.value
  if (!rollingDetail.value) return null
  if (p.inProgress) {
    return {
      cls: 'is-live',
      title: 'Rolling in progress',
      detail: [
        `${p.done} done`,
        `${p.active} still to visit`,
        p.lockName ? `Lock · ${p.lockName}` : null,
      ]
        .filter(Boolean)
        .join(' · '),
    }
  }
  if (p.closed) {
    return {
      cls: 'is-closed',
      title: 'Van session closed today',
      detail: `${p.done} visited · queue can still take this order`,
    }
  }
  if (p.done > 0) {
    return {
      cls: 'is-partial',
      title: 'Some visits already done today',
      detail: `${p.done} completed · ${p.active} still open`,
    }
  }
  return null
})

const orderCustomer = computed(() => {
  const o = props.order
  if (!o) return null
  const c = customersStore.byId(o.customerId)
  return {
    id: o.customerId,
    name: c?.name || o.customerName || `#${o.customerId}`,
    phone: c?.phone || o.customerPhone || '',
    avatarPath: c?.avatarPath || o.customerAvatarPath || '',
    cityArea: c?.cityArea || o.customerArea || '',
    cardNo: c?.cardNo || o.customerCardNo || '',
  }
})

const orderLinesText = computed(() => {
  const lines = props.order?.lines || []
  if (!lines.length) return '—'
  return lines.map((l) => `${l.productName || 'Product'} ×${l.qty}`).join(' · ')
})

const customerAlreadyOnQueue = computed(() => {
  const cid = Number(props.order?.customerId)
  if (!cid) return false
  return stops.value.some((s) => Number(s.customerId) === cid)
})

function typeLabel(type) {
  return type === 'NEW_ORDERS' ? 'New Orders' : 'Standard Daily'
}

function linesText(lines) {
  if (!lines?.length) return '—'
  return lines.map((l) => `${l.productName} ×${l.qty}`).join(' · ')
}

function stopPerson(stop) {
  return {
    name: stop.customerName || '',
    photo: stop.customerAvatarPath || '',
    phone: stop.customerPhone || '',
    address: stop.customerArea || '',
    cardNo: stop.customerCardNo || '',
  }
}

function isOrderStop(stop) {
  return Number(stop.customerId) === Number(props.order?.customerId)
}

function isDoneStop(stop) {
  return !!stop?.visitedToday
}

/** Keep completed visits first (locked), then active queue. */
function normalizeStopOrder(list) {
  const done = []
  const active = []
  for (const s of list || []) {
    if (s.visitedToday) done.push(s)
    else active.push(s)
  }
  return [...done, ...active]
}

function rebuildStops(done, active) {
  stops.value = [...done, ...active]
}

function activeIndexInStops(globalIdx) {
  const stop = stops.value[globalIdx]
  if (!stop || stop.visitedToday) return -1
  return activeStops.value.findIndex(
    (s) =>
      (s.id != null && stop.id != null && Number(s.id) === Number(stop.id)) ||
      Number(s.customerId) === Number(stop.customerId),
  )
}

function setDriverId(v) {
  crew.driverUserId = v === '' || v == null ? null : Number(v)
  if (crew.helperUserId != null && Number(crew.helperUserId) === Number(crew.driverUserId)) {
    crew.helperUserId = null
  }
}

function setHelperId(v) {
  crew.helperUserId = v === '' || v == null ? null : Number(v)
}

function close() {
  emit('close')
}

function reset() {
  error.value = ''
  loading.value = false
  loadingRolling.value = false
  saving.value = false
  selectedRollingId.value = ''
  rollingDetail.value = null
  stops.value = []
  crew.driverUserId = null
  crew.helperUserId = null
  dragFrom.value = null
  dragOver.value = null
}

function ensureCustomerOnStops(list) {
  const customer = orderCustomer.value
  if (!customer?.id) return normalizeStopOrder(list)
  const cid = Number(customer.id)
  const normalized = normalizeStopOrder(list)
  if (normalized.some((s) => Number(s.customerId) === cid)) return normalized

  const done = normalized.filter((s) => s.visitedToday)
  const active = normalized.filter((s) => !s.visitedToday)
  // Insert new order at the top of the active (still-to-visit) list.
  active.unshift({
    id: null,
    customerId: cid,
    customerName: customer.name,
    customerPhone: customer.phone,
    customerAvatarPath: customer.avatarPath,
    customerArea: customer.cityArea,
    customerCardNo: customer.cardNo,
    sortOrder: done.length,
    standingDaily: [],
    mergedForDate: props.order?.lines?.map((l) => ({
      productId: l.productId,
      productName: l.productName,
      qty: l.qty,
    })) || [],
    visitedToday: false,
    _fromOrder: true,
  })
  return [...done, ...active]
}

async function bootstrap() {
  reset()
  if (!props.order?.id) return
  loading.value = true
  error.value = ''
  try {
    await Promise.all([
      helpersStore.ensureLoaded({ force: true }),
      customersStore.ensureLoaded(),
    ])
    const { data } = await http.get('/rollings')
    rollings.value = Array.isArray(data) ? data : []

    // Prefer New Orders rolling, else rolling already driven by current assignee, else first.
    const assigneeId = props.order.helperId != null ? Number(props.order.helperId) : null
    const preferred =
      rollings.value.find((r) => r.type === 'NEW_ORDERS')?.id ||
      (assigneeId
        ? rollings.value.find((r) => Number(r.crew?.driverUserId) === assigneeId)?.id
        : null) ||
      rollings.value[0]?.id ||
      null

    if (preferred) {
      selectedRollingId.value = preferred
      await loadRolling(preferred)
    }
  } catch (e) {
    error.value = apiErrorMessage(e, 'Failed to open assign')
  } finally {
    loading.value = false
  }
}

async function loadRolling(id) {
  if (!id) {
    rollingDetail.value = null
    stops.value = []
    crew.driverUserId = null
    crew.helperUserId = null
    return
  }
  try {
    const { data } = await http.get(`/rollings/${id}`)
    rollingDetail.value = data
    crew.driverUserId = data.crew?.driverUserId || props.order?.helperId || null
    crew.helperUserId = data.crew?.helperUserId || null
    if (
      crew.helperUserId != null &&
      Number(crew.helperUserId) === Number(crew.driverUserId)
    ) {
      crew.helperUserId = null
    }
    stops.value = ensureCustomerOnStops((data.stops || []).map((s) => ({ ...s })))
  } catch (e) {
    error.value = apiErrorMessage(e, 'Failed to load rolling')
    rollingDetail.value = null
    stops.value = []
  }
}

async function onRollingChange(id) {
  error.value = ''
  selectedRollingId.value = id === '' || id == null ? '' : Number(id)
  if (!selectedRollingId.value) {
    rollingDetail.value = null
    stops.value = []
    crew.driverUserId = null
    crew.helperUserId = null
    return
  }
  loadingRolling.value = true
  try {
    await loadRolling(selectedRollingId.value)
  } finally {
    loadingRolling.value = false
  }
}

function onStopDragStart(e, idx) {
  const stop = stops.value[idx]
  if (!stop || isDoneStop(stop)) {
    e.preventDefault()
    return
  }
  dragFrom.value = idx
  dragOver.value = idx
  if (e.dataTransfer) {
    e.dataTransfer.effectAllowed = 'move'
    e.dataTransfer.setData('text/plain', String(idx))
  }
}

function onStopDragOver(e, idx) {
  e.preventDefault()
  const target = stops.value[idx]
  // Completed stops are locked — only reorder inside the active list.
  if (isDoneStop(target) || (dragFrom.value != null && isDoneStop(stops.value[dragFrom.value]))) {
    if (e.dataTransfer) e.dataTransfer.dropEffect = 'none'
    return
  }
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
  if (from < 0 || from >= stops.value.length || idx < 0 || idx >= stops.value.length) return
  if (isDoneStop(stops.value[from]) || isDoneStop(stops.value[idx])) return

  const done = doneStops.value.slice()
  const active = activeStops.value.slice()
  const fromActive = activeIndexInStops(from)
  const toActive = activeIndexInStops(idx)
  if (fromActive < 0 || toActive < 0) return
  const [item] = active.splice(fromActive, 1)
  active.splice(toActive, 0, item)
  rebuildStops(done, active)
}

function onStopDragEnd() {
  dragFrom.value = null
  dragOver.value = null
}

function moveStop(idx, delta) {
  if (isDoneStop(stops.value[idx])) return
  const done = doneStops.value.slice()
  const active = activeStops.value.slice()
  const fromActive = activeIndexInStops(idx)
  if (fromActive < 0) return
  const toActive = fromActive + delta
  if (toActive < 0 || toActive >= active.length) return
  const [item] = active.splice(fromActive, 1)
  active.splice(toActive, 0, item)
  rebuildStops(done, active)
}

function canMoveUp(idx) {
  if (isDoneStop(stops.value[idx])) return false
  return activeIndexInStops(idx) > 0
}

function canMoveDown(idx) {
  if (isDoneStop(stops.value[idx])) return false
  const ai = activeIndexInStops(idx)
  return ai >= 0 && ai < activeStops.value.length - 1
}

async function save() {
  error.value = ''
  const o = props.order
  if (!o?.id) {
    error.value = 'No order selected'
    return
  }
  if (!selectedRollingId.value || !rollingDetail.value) {
    error.value = 'Choose a rolling'
    return
  }
  if (!crew.driverUserId) {
    error.value = 'Driver is required'
    return
  }
  if (crew.helperUserId && Number(crew.helperUserId) === Number(crew.driverUserId)) {
    error.value = 'Helper must be different from driver'
    return
  }
  if (!customerAlreadyOnQueue.value) {
    stops.value = ensureCustomerOnStops(stops.value)
  }

  saving.value = true
  try {
    const detail = rollingDetail.value
    const rollingBody = {
      name: detail.name,
      type: detail.type,
      repeatDaily: detail.type === 'STANDARD_DAILY',
      forDate: detail.type === 'NEW_ORDERS' ? detail.forDate : null,
      active: detail.active !== false,
      crew: {
        driverUserId: Number(crew.driverUserId),
        helperUserId: crew.helperUserId ? Number(crew.helperUserId) : null,
      },
      stops: stops.value.map((s, i) => ({
        customerId: Number(s.customerId),
        sortOrder: i,
      })),
    }

    // Driver gets the order notification (order.helperId = field assignee).
    const orderBody = {
      customerId: o.customerId,
      helperId: Number(crew.driverUserId),
      scheduledAt: o.scheduledAt,
      deliveryAddress: o.deliveryAddress || null,
      mapLink: o.mapLink || null,
      notes: o.notes || null,
      advancePaid: o.advancePaid ?? 0,
      advancePaymentMode: o.advancePaymentMode || null,
      lines: (o.lines || []).map((l) => ({ productId: l.productId, qty: l.qty })),
    }

    await http.put(`/rollings/${detail.id}`, rollingBody)
    await http.put(`/orders/${o.id}`, orderBody)
    emit('saved')
  } catch (e) {
    error.value = apiErrorMessage(e, 'Failed to assign order')
  } finally {
    saving.value = false
  }
}

watch(
  () => [props.open, props.order?.id],
  ([open]) => {
    if (open) bootstrap()
    else reset()
  },
)
</script>

<template>
  <Teleport to="body">
    <div v-if="open" class="bill-modal assign-order-modal">
      <div class="bill-modal-backdrop" @click="close" />
      <div
        class="bill-modal-panel assign-order-panel"
        role="dialog"
        aria-modal="true"
        aria-labelledby="assignOrderTitle"
      >
        <div class="assign-order-head">
          <div class="assign-order-head-copy">
            <h3 id="assignOrderTitle">Assign order</h3>
            <p class="muted assign-order-sub">
              Pick rolling · set driver · drag visits to set priority
            </p>
          </div>
          <button type="button" class="modal-close-btn" aria-label="Close" @click="close">×</button>
        </div>

        <div class="assign-order-body">
          <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
          <p v-else-if="loading" class="muted assign-order-loading">Loading…</p>

          <template v-if="!loading && order">
            <div class="assign-order-summary">
              <span class="person-cell">
                <PersonAvatar
                  type="customer"
                  :name="orderCustomer?.name"
                  :photo="orderCustomer?.avatarPath"
                  :phone="orderCustomer?.phone"
                  :address="orderCustomer?.cityArea"
                  :card-no="orderCustomer?.cardNo"
                  size="sm"
                />
                <span class="cell-stack">
                  <span class="person-cell-name-row">
                    <strong>{{ orderCustomer?.name }}</strong>
                    <CustomerCardChip :card-no="orderCustomer?.cardNo" />
                  </span>
                  <small class="muted">{{ orderLinesText }}</small>
                </span>
              </span>
            </div>

            <div class="form-grid two assign-order-fields">
              <div class="form-field span-2">
                <label>Rolling <span class="req">*</span></label>
                <IosSelectField
                  :model-value="selectedRollingId"
                  :options="rollingOptions"
                  searchable
                  placeholder="Select rolling…"
                  aria-label="Rolling"
                  @update:model-value="onRollingChange"
                />
                <p v-if="rollingDetail" class="muted assign-hint">
                  {{ typeLabel(rollingDetail.type) }}
                  <template v-if="!customerAlreadyOnQueue">
                    · this customer will be added to the queue
                  </template>
                  <template v-else>
                    · customer already on this rolling
                  </template>
                </p>
              </div>

              <div class="form-field">
                <label>Driver <span class="req">*</span></label>
                <HelperSuggestField
                  :model-value="crew.driverUserId ?? ''"
                  :helpers="fieldStaff"
                  :include-all="false"
                  placeholder="Select driver"
                  aria-label="Driver"
                  wrap-class="assign-suggest-wrap"
                  @update:model-value="setDriverId"
                />
              </div>

              <div class="form-field">
                <label>Helper <span class="muted">optional</span></label>
                <HelperSuggestField
                  :model-value="crew.helperUserId ?? ''"
                  :helpers="helperCandidates"
                  :include-all="true"
                  all-label="None · driver alone"
                  placeholder="None · driver alone"
                  aria-label="Helper"
                  wrap-class="assign-suggest-wrap"
                  @update:model-value="setHelperId"
                />
              </div>
            </div>

            <p v-if="loadingRolling" class="muted assign-order-loading">Loading rolling…</p>

            <section v-else-if="rollingDetail" class="assign-queue">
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
                  <span class="assign-pill">{{ rollingProgress.done }} done</span>
                  <span class="assign-pill is-open">{{ rollingProgress.active }} open</span>
                </span>
              </div>

              <div class="assign-queue-head">
                <div>
                  <h4>Visit priority</h4>
                  <p class="muted">
                    Completed stops stay locked · drag only within still-to-visit
                  </p>
                </div>
                <span v-if="stops.length" class="assign-queue-count">
                  {{ rollingProgress.active }} open / {{ stops.length }}
                </span>
              </div>

              <div class="table-wrap assign-queue-table">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th class="assign-col-num">#</th>
                      <th>Customer</th>
                      <th>Products</th>
                      <th class="assign-col-actions"></th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-if="!stops.length">
                      <td colspan="4" class="muted assign-empty">No stops on this rolling yet</td>
                    </tr>
                    <tr
                      v-for="(s, idx) in stops"
                      :key="s.id || `c-${s.customerId}`"
                      class="assign-stop-row"
                      :class="{
                        'is-dragging': dragFrom === idx,
                        'is-drag-over': dragOver === idx && dragFrom !== idx && !isDoneStop(s),
                        'is-order-stop': isOrderStop(s) && !isDoneStop(s),
                        'is-done': isDoneStop(s),
                      }"
                      :draggable="!isDoneStop(s)"
                      :aria-disabled="isDoneStop(s) ? 'true' : undefined"
                      @dragstart="onStopDragStart($event, idx)"
                      @dragover="onStopDragOver($event, idx)"
                      @drop="onStopDrop($event, idx)"
                      @dragend="onStopDragEnd"
                    >
                      <td class="assign-col-num">
                        <span class="assign-num-cell">
                          <span
                            v-if="!isDoneStop(s)"
                            class="assign-drag-handle"
                            title="Drag to reorder"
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
                      </td>
                      <td>
                        <span class="person-cell">
                          <PersonAvatar
                            type="customer"
                            v-bind="stopPerson(s)"
                            size="sm"
                          />
                          <span class="cell-stack">
                            <span class="person-cell-name-row">
                              <strong>{{ s.customerName || `#${s.customerId}` }}</strong>
                              <CustomerCardChip :card-no="s.customerCardNo" />
                              <span v-if="isDoneStop(s)" class="assign-done-badge">Done today</span>
                              <span v-else-if="isOrderStop(s)" class="assign-this-order">This order</span>
                            </span>
                            <small v-if="s.customerArea || s.customerPhone" class="muted">
                              {{ [s.customerArea, s.customerPhone].filter(Boolean).join(' · ') }}
                            </small>
                          </span>
                        </span>
                      </td>
                      <td>
                        {{
                          linesText(
                            rollingDetail.type === 'NEW_ORDERS'
                              ? s.mergedForDate
                              : s.standingDaily?.length
                                ? s.standingDaily
                                : s.mergedForDate,
                          )
                        }}
                      </td>
                      <td class="assign-col-actions">
                        <div v-if="!isDoneStop(s)" class="assign-stop-actions">
                          <button
                            type="button"
                            class="btn btn-ghost btn-sm"
                            title="Move up"
                            :disabled="!canMoveUp(idx)"
                            @click="moveStop(idx, -1)"
                          >
                            ↑
                          </button>
                          <button
                            type="button"
                            class="btn btn-ghost btn-sm"
                            title="Move down"
                            :disabled="!canMoveDown(idx)"
                            @click="moveStop(idx, 1)"
                          >
                            ↓
                          </button>
                        </div>
                        <span v-else class="assign-locked muted" title="Already visited today">Locked</span>
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </section>

            <div class="form-actions assign-save-bar">
              <button type="button" class="btn btn-ghost" :disabled="saving" @click="close">
                Cancel
              </button>
              <button type="button" class="btn btn-primary" :disabled="saving" @click="save">
                {{ saving ? 'Assigning…' : 'Assign order' }}
              </button>
            </div>
          </template>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<style scoped>
.assign-order-panel {
  width: min(720px, 96vw);
  max-height: min(92vh, 92dvh);
  padding: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  background: #fff;
  border: 1px solid rgba(124, 108, 240, 0.14);
  box-shadow: 0 28px 64px rgba(76, 58, 160, 0.28);
}

.assign-order-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem;
  flex-shrink: 0;
  padding: 0.9rem 1rem 0.75rem;
  border-bottom: 1px solid rgba(124, 108, 240, 0.12);
}

.assign-order-head h3 {
  margin: 0;
  font-size: 1.05rem;
  font-weight: 800;
  color: var(--ink, #1e1a2e);
  line-height: 1.25;
}

.assign-order-sub {
  margin: 0.28rem 0 0;
  font-size: 0.75rem;
  line-height: 1.35;
}

.assign-order-body {
  margin: 0;
  padding: 0.85rem 1rem 1rem;
  overflow: auto;
  min-height: 0;
  flex: 1;
}

.assign-order-loading {
  margin: 0.35rem 0 0.75rem;
}

.assign-order-summary {
  margin: 0 0 0.85rem;
  padding: 0.65rem 0.75rem;
  border-radius: 12px;
  background: rgba(30, 41, 59, 0.04);
  border: 1px solid rgba(30, 41, 59, 0.06);
}

.assign-order-fields {
  margin-top: 0.15rem;
}

.assign-hint {
  margin: 0.35rem 0 0;
  font-size: 0.72rem;
}

.assign-suggest-wrap {
  width: 100%;
}

.assign-suggest-wrap :deep(.helper-suggest-field) {
  width: 100%;
}

.assign-queue {
  margin-top: 1rem;
  padding-top: 0.85rem;
  border-top: 1px solid rgba(30, 41, 59, 0.08);
}

.assign-progress-banner {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem;
  flex-wrap: wrap;
  margin: 0 0 0.85rem;
  padding: 0.7rem 0.8rem;
  border-radius: 12px;
  border: 1px solid rgba(30, 41, 59, 0.1);
  background: rgba(30, 41, 59, 0.04);
}

.assign-progress-banner.is-live {
  border-color: rgba(234, 179, 8, 0.35);
  background: rgba(250, 204, 21, 0.12);
}

.assign-progress-banner.is-closed {
  border-color: rgba(100, 116, 139, 0.25);
  background: rgba(148, 163, 184, 0.12);
}

.assign-progress-banner.is-partial {
  border-color: rgba(59, 130, 246, 0.28);
  background: rgba(59, 130, 246, 0.08);
}

.assign-progress-copy {
  display: flex;
  flex-direction: column;
  gap: 0.15rem;
  min-width: 0;
}

.assign-progress-copy strong {
  font-size: 0.84rem;
  font-weight: 750;
  color: var(--ink, #1e1a2e);
}

.assign-progress-copy span {
  font-size: 0.72rem;
  color: var(--muted);
}

.assign-progress-pills {
  display: inline-flex;
  gap: 0.35rem;
  flex-shrink: 0;
}

.assign-pill {
  display: inline-flex;
  align-items: center;
  padding: 0.18rem 0.5rem;
  border-radius: 999px;
  font-size: 0.68rem;
  font-weight: 750;
  background: rgba(30, 41, 59, 0.08);
  color: var(--muted);
}

.assign-pill.is-open {
  background: rgba(34, 197, 94, 0.14);
  color: #15803d;
}

.assign-queue-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem;
  margin-bottom: 0.55rem;
}

.assign-queue-head h4 {
  margin: 0;
  font-size: 0.92rem;
  font-weight: 750;
}

.assign-queue-head .muted {
  margin: 0.2rem 0 0;
  font-size: 0.75rem;
}

.assign-queue-count {
  flex-shrink: 0;
  margin-top: 0.15rem;
  font-size: 0.72rem;
  font-weight: 700;
  color: var(--muted);
  padding: 0.2rem 0.5rem;
  border-radius: 999px;
  background: rgba(30, 41, 59, 0.06);
}

.assign-empty {
  text-align: center;
  padding: 1.1rem 0.75rem !important;
}

.assign-col-num {
  width: 3.6rem;
  color: var(--muted);
  vertical-align: middle;
}

.assign-num-cell {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
}

.assign-drag-handle {
  display: inline-grid;
  place-items: center;
  color: #9b92b8;
  cursor: grab;
  flex-shrink: 0;
}

.assign-drag-handle:active {
  cursor: grabbing;
}

.assign-stop-row {
  cursor: grab;
}

.assign-stop-row.is-dragging {
  opacity: 0.45;
  cursor: grabbing;
}

.assign-stop-row.is-drag-over td {
  box-shadow: inset 0 2px 0 0 var(--primary, #7c6cf0);
  background: rgba(124, 108, 240, 0.06);
}

.assign-stop-row.is-order-stop td {
  background: rgba(34, 197, 94, 0.06);
}

.assign-stop-row.is-done {
  cursor: default;
  opacity: 0.55;
}

.assign-stop-row.is-done td {
  background: rgba(148, 163, 184, 0.1);
  color: #64748b;
}

.assign-stop-row.is-done .person-cell {
  filter: grayscale(0.35);
}

.assign-this-order,
.assign-done-badge {
  display: inline-flex;
  align-items: center;
  margin-left: 0.35rem;
  padding: 0.08rem 0.4rem;
  border-radius: 999px;
  font-size: 0.65rem;
  font-weight: 750;
  letter-spacing: 0.02em;
  text-transform: uppercase;
}

.assign-this-order {
  color: #15803d;
  background: rgba(34, 197, 94, 0.14);
}

.assign-done-badge {
  color: #475569;
  background: rgba(100, 116, 139, 0.16);
}

.assign-col-actions {
  width: 1%;
  white-space: nowrap;
  text-align: right;
}

.assign-stop-actions {
  display: inline-flex;
  gap: 0.15rem;
  justify-content: flex-end;
}

.assign-locked {
  font-size: 0.68rem;
  font-weight: 650;
}

.assign-save-bar {
  margin-top: 0.85rem;
}

.person-cell {
  display: inline-flex;
  align-items: flex-start;
  gap: 0.45rem;
  min-width: 0;
  max-width: 22rem;
}

.person-cell .cell-stack {
  min-width: 0;
  overflow: hidden;
}

.person-cell-name-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.2rem;
}

.req {
  color: #dc2626;
}

@media (max-width: 700px) {
  .assign-save-bar .btn {
    flex: 1;
  }
}
</style>
