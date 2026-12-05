<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '@/api/http'
import RollingFormModal from '@/components/RollingFormModal.vue'
import { apiErrorMessage } from '@/utils/apiError'

const router = useRouter()

const rows = ref([])
const loading = ref(false)
const error = ref('')
const showForm = ref(false)
const editId = ref(null)

const kpi = computed(() => {
  const list = Array.isArray(rows.value) ? rows.value : []
  const active = list.filter((r) => r.active !== false).length
  const done = list.reduce((s, r) => s + (Number(r.doneToday) || 0), 0)
  const stops = list.reduce((s, r) => s + (Number(r.stopCount) || 0), 0)
  return {
    active,
    done,
    stops,
    pending: Math.max(0, stops - done),
    total: list.length,
  }
})

function typeLabel(type) {
  return type === 'NEW_ORDERS' ? 'New Orders' : 'Standard Daily'
}

function typeBadge(type) {
  return type === 'NEW_ORDERS' ? 'badge-partial' : 'badge-paid'
}

function displayName(r) {
  const name = (r?.name || '').trim()
  return name || 'Untitled rolling'
}

function crewLabel(crew) {
  if (!crew?.driverName && !crew?.driverUserId) return 'No crew'
  const driver = crew.driverName || `#${crew.driverUserId}`
  if (!crew.helperUserId) return `${driver} · solo`
  return `${driver} + ${crew.helperName || `#${crew.helperUserId}`}`
}

function todayLabel(r) {
  if (r.type === 'NEW_ORDERS' && !(r.doneToday || r.pendingToday)) {
    return 'Leftover pool'
  }
  const done = r.doneToday || 0
  const pending = r.pendingToday || 0
  return `${done} done · ${pending} left`
}

async function loadList() {
  loading.value = true
  error.value = ''
  try {
    const { data } = await http.get('/rollings')
    rows.value = Array.isArray(data) ? data : []
  } catch (e) {
    error.value = apiErrorMessage(e, 'Failed to load rollings')
    rows.value = []
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editId.value = null
  showForm.value = true
}

function closeForm() {
  showForm.value = false
  editId.value = null
}

function openDetail(row) {
  router.push({ name: 'rolling-detail', params: { id: row.id } })
}

async function onSaved(data) {
  showForm.value = false
  editId.value = null
  await loadList()
  if (data?.id) {
    router.push({ name: 'rolling-detail', params: { id: data.id } })
  }
}

onMounted(loadList)
</script>

<template>
  <div class="screen active rolling-page">
    <div class="ledger-head">
      <div>
        <h2>Rolling</h2>
        <p class="muted">Delivery queues · crew · van load</p>
      </div>
      <div class="row-actions">
        <button type="button" class="btn btn-primary" @click="openCreate">＋ New Rolling</button>
      </div>
    </div>

    <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>

    <div class="kpi-grid">
      <div class="kpi"><span>Active</span><strong>{{ kpi.active }}</strong></div>
      <div class="kpi"><span>Stops done</span><strong>{{ kpi.done }} / {{ kpi.stops }}</strong></div>
      <div class="kpi"><span>Pending</span><strong>{{ kpi.pending }}</strong></div>
      <div class="kpi"><span>Rollings</span><strong>{{ kpi.total }}</strong></div>
    </div>

    <div class="table-wrap rolling-list-wrap">
      <table class="data-table">
        <thead>
          <tr>
            <th>Rolling</th>
            <th>Type</th>
            <th>Crew</th>
            <th>Stops</th>
            <th>Today</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="5" class="muted rolling-empty">Loading…</td>
          </tr>
          <tr v-else-if="!rows.length">
            <td colspan="5" class="muted rolling-empty">
              No rollings yet — create a new rolling to get started
            </td>
          </tr>
          <tr
            v-for="r in rows"
            :key="r.id"
            class="rolling-row"
            tabindex="0"
            @click="openDetail(r)"
            @keydown.enter.prevent="openDetail(r)"
          >
            <td>
              <strong>{{ displayName(r) }}</strong>
              <small v-if="r.forDate" class="rolling-sub">{{ r.forDate }}</small>
            </td>
            <td>
              <span class="badge" :class="typeBadge(r.type)">{{ typeLabel(r.type) }}</span>
            </td>
            <td>
              <span :class="{ muted: !r.crew?.driverUserId }">{{ crewLabel(r.crew) }}</span>
            </td>
            <td>{{ r.stopCount ?? 0 }}</td>
            <td>
              <span class="rolling-today">{{ todayLabel(r) }}</span>
              <small v-if="r.sessionStatus" class="rolling-sub">{{ r.sessionStatus }}</small>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <RollingFormModal :open="showForm" :rolling-id="editId" @close="closeForm" @saved="onSaved" />
  </div>
</template>

<style scoped>
.rolling-page .rolling-list-wrap {
  margin-top: 0.85rem;
}

.rolling-row {
  cursor: pointer;
}

.rolling-row:hover td {
  background: rgba(124, 108, 240, 0.06);
}

.rolling-row:focus-visible {
  outline: 2px solid rgba(124, 108, 240, 0.45);
  outline-offset: -2px;
}

.rolling-sub {
  display: block;
  margin-top: 0.15rem;
  color: var(--muted);
  font-size: 0.72rem;
  font-weight: 500;
}

.rolling-today {
  display: block;
}

.rolling-empty {
  text-align: center;
  padding: 1.1rem 0.75rem !important;
}
</style>
