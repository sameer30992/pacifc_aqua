<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import http from '@/api/http'
import AppConfirmDialog from '@/components/AppConfirmDialog.vue'
import CustomerCardChip from '@/components/CustomerCardChip.vue'
import PersonAvatar from '@/components/PersonAvatar.vue'
import ProductQtyPills from '@/components/ProductQtyPills.vue'
import RollingFormModal from '@/components/RollingFormModal.vue'
import { apiErrorMessage } from '@/utils/apiError'
import { useCustomersStore } from '@/stores/customers'

const route = useRoute()
const router = useRouter()
const customersStore = useCustomersStore()

const detail = ref(null)
const loading = ref(false)
const deleting = ref(false)
const error = ref('')
const showEdit = ref(false)
const confirmDelete = reactive({
  open: false,
})

const rollingId = computed(() => Number(route.params.id))

const isNewOrders = computed(() => detail.value?.type === 'NEW_ORDERS')
const title = computed(() => detail.value?.name?.trim() || 'Rolling')
const queueStops = computed(() =>
  (detail.value?.stops || []).map((s) => ({
    stop: s,
    person: stopDisplay(s),
  })),
)

const statusStats = computed(() => {
  const stops = detail.value?.stops || []
  const done = stops.filter((s) => s.visitedToday).length
  const session = detail.value?.todaySession
  const lifted = (session?.lines || []).reduce((n, l) => n + (Number(l.qtyLifted) || 0), 0)
  const delivered = (session?.lines || []).reduce((n, l) => n + (Number(l.qtyDelivered) || 0), 0)
  const empties = (session?.lines || []).reduce((n, l) => n + (Number(l.qtyEmpties) || 0), 0)
  return {
    done,
    pending: Math.max(0, stops.length - done),
    total: stops.length,
    sessionStatus: session?.status || 'Not loaded',
    lifted,
    delivered,
    empties,
    lockName: session?.loadLockUserName || null,
  }
})

function typeLabel(type) {
  return type === 'NEW_ORDERS' ? 'New Orders' : 'Standard Daily'
}

function typeBadge(type) {
  return type === 'NEW_ORDERS' ? 'badge-partial' : 'badge-paid'
}

function crewLabel(crew) {
  if (!crew?.driverName && !crew?.driverUserId) return 'No crew'
  const driver = crew.driverName || `#${crew.driverUserId}`
  if (!crew.helperUserId) return `${driver} · solo`
  return `${driver} + ${crew.helperName || `#${crew.helperUserId}`}`
}

function sessionLoadLines(lines) {
  return (lines || [])
    .filter((l) => (Number(l.qtyLifted) || 0) > 0)
    .map((l) => ({
      productId: l.productId,
      productName: l.productName,
      qty: Number(l.qtyLifted) || 0,
    }))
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

function stopStatus(stop) {
  if (stop.visitedToday) return { text: 'Done', cls: 'badge-paid' }
  return { text: 'Pending', cls: 'badge-partial' }
}

function stopDisplay(stop) {
  const c = customersStore.byId(stop.customerId)
  return {
    name: stop.customerName || c?.name || `#${stop.customerId}`,
    photo: stop.customerAvatarPath || c?.avatarPath || '',
    phone: stop.customerPhone || c?.phone || '',
    address: stop.customerArea || c?.cityArea || '',
    cardNo: stop.customerCardNo || c?.cardNo || '',
  }
}

async function loadDetail() {
  if (!rollingId.value) {
    error.value = 'Invalid rolling'
    detail.value = null
    return
  }
  loading.value = true
  error.value = ''
  try {
    const { data } = await http.get(`/rollings/${rollingId.value}`)
    detail.value = data
  } catch (e) {
    error.value = apiErrorMessage(e, 'Failed to load rolling')
    detail.value = null
  } finally {
    loading.value = false
  }
}

function goBack() {
  router.push({ name: 'rolling' })
}

function openEdit() {
  showEdit.value = true
}

function closeEdit() {
  showEdit.value = false
}

function askDelete() {
  if (!detail.value || deleting.value) return
  confirmDelete.open = true
}

function cancelDelete() {
  confirmDelete.open = false
}

async function confirmDeleteRolling() {
  if (!detail.value || deleting.value) return
  const id = detail.value.id
  confirmDelete.open = false
  deleting.value = true
  error.value = ''
  try {
    await http.delete(`/rollings/${id}`)
    await router.replace({ name: 'rolling' })
  } catch (e) {
    error.value = apiErrorMessage(e, 'Failed to delete rolling')
    deleting.value = false
  }
}

async function onSaved(data) {
  showEdit.value = false
  detail.value = data
  await loadDetail()
}

watch(rollingId, () => {
  showEdit.value = false
  confirmDelete.open = false
  loadDetail()
})

onMounted(async () => {
  await customersStore.ensureLoaded()
  await loadDetail()
})
</script>

<template>
  <div class="screen active rolling-detail-page">
    <button type="button" class="back-link rolling-back" @click="goBack">← Rolling</button>
    <div class="ledger-head">
      <div>
        <h2>{{ title }}</h2>
        <p class="muted rolling-detail-sub">
          Today’s status
          <template v-if="detail">
            ·
            <span class="badge" :class="typeBadge(detail.type)">{{ typeLabel(detail.type) }}</span>
          </template>
        </p>
      </div>
      <div class="row-actions">
        <button
          type="button"
          class="btn btn-ghost is-danger"
          :disabled="!detail || deleting"
          @click="askDelete"
        >
          Delete
        </button>
        <button type="button" class="btn btn-ghost" :disabled="!detail || deleting" @click="openEdit">
          Edit
        </button>
      </div>
    </div>

    <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
    <p v-else-if="loading" class="muted rolling-empty-msg">Loading…</p>

    <template v-else-if="detail">
      <div class="rolling-status-meta" :class="{ 'is-two': !isNewOrders }">
        <div>
          <span class="rolling-meta-label">Crew</span>
          <strong>{{ crewLabel(detail.crew) }}</strong>
        </div>
        <div v-if="isNewOrders">
          <span class="rolling-meta-label">For date</span>
          <strong>{{ detail.forDate || 'Today' }}</strong>
        </div>
        <div>
          <span class="rolling-meta-label">Van session</span>
          <strong>{{ statusStats.sessionStatus }}</strong>
          <small v-if="statusStats.lockName" class="rolling-sub">Lock · {{ statusStats.lockName }}</small>
        </div>
      </div>

      <div class="kpi-grid rolling-status-kpis">
        <div class="kpi"><span>Stops done</span><strong>{{ statusStats.done }} / {{ statusStats.total }}</strong></div>
        <div class="kpi"><span>Pending</span><strong>{{ statusStats.pending }}</strong></div>
        <div class="kpi"><span>Lifted</span><strong>{{ statusStats.lifted }}</strong></div>
        <div class="kpi"><span>Delivered</span><strong>{{ statusStats.delivered }}</strong></div>
        <div class="kpi"><span>Empties</span><strong>{{ statusStats.empties }}</strong></div>
        <div class="kpi rolling-load-kpi">
          <span>Load</span>
          <div class="rolling-load-summary">
            <ProductQtyPills :lines="sessionLoadLines(detail.todaySession?.lines)" tip />
          </div>
        </div>
      </div>

      <section class="rolling-queue">
        <div class="rolling-queue-head">
          <div>
            <h4>{{ isNewOrders ? 'Leftover order queue' : 'Customer queue' }}</h4>
            <p class="muted">Read-only progress for today</p>
          </div>
          <span class="rolling-queue-count">{{ statusStats.total }} stops</span>
        </div>
        <div class="table-wrap rolling-queue-table">
          <table class="data-table">
            <thead>
              <tr>
                <th class="rolling-col-num">#</th>
                <th>Customer</th>
                <th>{{ isNewOrders ? 'Products' : 'Standing daily' }}</th>
                <th v-if="!isNewOrders">Today merge</th>
                <th>Status</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="!(detail.stops || []).length">
                <td :colspan="isNewOrders ? 4 : 5" class="muted rolling-empty">No stops in this rolling</td>
              </tr>
              <tr v-for="({ stop: s, person }, idx) in queueStops" :key="s.id || `st-${s.customerId}`">
                <td class="rolling-col-num">{{ idx + 1 }}</td>
                <td>
                  <span class="person-cell">
                    <PersonAvatar
                      type="customer"
                      v-bind="person"
                      :detail-to="{ name: 'billing', query: { customerId: s.customerId } }"
                      detail-label="Open billing"
                      size="sm"
                    />
                    <span class="cell-stack">
                      <span class="person-cell-name-row">
                        <strong>{{ person.name }}</strong>
                        <CustomerCardChip :card-no="person.cardNo" />
                      </span>
                      <small v-if="person.address || person.phone" class="muted">
                        {{ [person.address, person.phone].filter(Boolean).join(' · ') }}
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
                <td>
                  <span class="badge" :class="stopStatus(s).cls">{{ stopStatus(s).text }}</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>

    <RollingFormModal :open="showEdit" :rolling-id="rollingId" @close="closeEdit" @saved="onSaved" />

    <AppConfirmDialog
      :open="confirmDelete.open"
      title="Delete rolling?"
      :message="`Delete ${title}? It will be removed from the list.\nThis cannot be undone.`"
      confirm-label="Delete"
      cancel-label="Keep"
      danger
      @confirm="confirmDeleteRolling"
      @cancel="cancelDelete"
    />
  </div>
</template>

<style scoped>
.rolling-back {
  align-self: flex-start;
  margin: 0.15rem 0 0.75rem;
}

.row-actions .btn-ghost.is-danger {
  color: #be123c;
  border-color: rgba(190, 18, 60, 0.22);
}

.row-actions .btn-ghost.is-danger:hover:not(:disabled) {
  background: #fff1f2;
  border-color: rgba(190, 18, 60, 0.35);
}

.rolling-detail-page .ledger-head {
  margin-bottom: 0.75rem;
}

.rolling-detail-sub {
  margin: 0.2rem 0 0;
  font-size: 0.78rem;
  display: flex;
  align-items: center;
  gap: 0.35rem;
  flex-wrap: wrap;
}

.rolling-empty-msg {
  margin: 1rem 0;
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

.rolling-status-meta {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0.75rem;
  margin: 0.35rem 0 0.75rem;
}

.rolling-status-meta.is-two {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.rolling-meta-label {
  display: block;
  font-size: 0.68rem;
  font-weight: 700;
  color: var(--muted);
  margin-bottom: 0.15rem;
}

.rolling-status-kpis {
  margin-bottom: 0.25rem;
}

.rolling-load-kpi {
  grid-column: 1 / -1;
}

.rolling-load-summary {
  margin-top: 0.2rem;
  line-height: 1.25;
}

.rolling-load-summary :deep(.order-prods) {
  display: flex;
  flex-wrap: wrap;
  gap: 0.3rem;
  align-items: center;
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
  width: 2.5rem;
  color: var(--muted);
}

.person-cell {
  display: inline-flex;
  align-items: flex-start;
  gap: 0.45rem;
  min-width: 0;
  max-width: 18rem;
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

@media (max-width: 700px) {
  .rolling-status-meta {
    grid-template-columns: 1fr;
  }
}
</style>
