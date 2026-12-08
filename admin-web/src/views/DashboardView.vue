<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '@/api/http'
import PersonAvatar from '@/components/PersonAvatar.vue'
import { useCustomersStore } from '@/stores/customers'
import { useHelpersStore } from '@/stores/helpers'

const router = useRouter()
const customersStore = useCustomersStore()
const helpersStore = useHelpersStore()
const summary = ref(null)
const rollings = ref([])
const error = ref('')

function inr(n) {
  return new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 }).format(n || 0)
}

function customerPerson(row) {
  const c = customersStore.byId(row.customerId)
  return {
    name: c?.name || row.customerName || '',
    photo: c?.avatarPath || row.customerAvatarPath || '',
    phone: c?.phone || '',
    address: c?.cityArea || '',
    cardNo: c?.cardNo || '',
    balance: c?.outstanding,
  }
}

function helperPerson(row) {
  const h = helpersStore.byId(row.helperId)
  return {
    name: h?.name || row.helperName || '',
    photo: h?.avatarPath || row.helperAvatarPath || '',
    phone: h?.phone || '',
    email: h?.email || '',
    role: h?.role || '',
  }
}

onMounted(async () => {
  try {
    await Promise.all([
      customersStore.ensureLoaded(),
      helpersStore.ensureLoaded({ force: true }),
    ])
    const [{ data }, rollingRes] = await Promise.all([
      http.get('/dashboard/summary'),
      http.get('/rollings').catch(() => ({ data: [] })),
    ])
    summary.value = data
    rollings.value = (rollingRes.data || []).filter((r) => r.active).slice(0, 6)
  } catch (e) {
    error.value = e.response?.data?.message || 'Failed to load dashboard'
  }
})
</script>

<template>
  <div class="screen active">
    <div class="ledger-head">
      <div>
        <h2>SUM UP</h2>
        <p class="muted">Month overview</p>
      </div>
      <div class="row-actions">
        <button type="button" class="btn btn-primary" @click="router.push({ name: 'orders' })">＋ New order</button>
        <button type="button" class="btn btn-ghost" @click="router.push({ name: 'billing' })">＋ New visit</button>
      </div>
    </div>

    <p v-if="error" class="form-banner-error">{{ error }}</p>

    <template v-if="summary">
      <div class="kpi-grid">
        <div class="kpi"><span>Revenue</span><strong>{{ inr(summary.kpis.revenue) }}</strong></div>
        <div class="kpi"><span>Collected</span><strong>{{ inr(summary.kpis.collected) }}</strong></div>
        <div class="kpi"><span>Pending dues</span><strong>{{ inr(summary.kpis.pendingDues) }}</strong></div>
        <div class="kpi"><span>P&amp;S entries</span><strong>{{ summary.kpis.visitCount }}</strong></div>
        <div class="kpi"><span>Top product</span><strong>{{ summary.kpis.topProduct }}</strong></div>
        <div class="kpi"><span>Field staff active</span><strong>{{ summary.kpis.staffPresent }}</strong></div>
      </div>

      <div v-if="rollings.length" class="ledger-head" style="margin-top:0.85rem">
        <div>
          <h2 style="font-size:1rem">Today’s rollings</h2>
        </div>
        <button type="button" class="btn btn-ghost btn-sm" @click="router.push({ name: 'rolling' })">Open Rolling →</button>
      </div>
      <div v-if="rollings.length" class="kpi-grid">
        <button
          v-for="r in rollings"
          :key="r.id"
          type="button"
          class="kpi"
          style="text-align:left;cursor:pointer;border:0;width:100%"
          @click="router.push({ name: 'rolling-detail', params: { id: r.id } })"
        >
          <span>{{ r.type === 'NEW_ORDERS' ? 'New Orders Rolling' : 'Standard Daily Rolling' }}</span>
          <strong>{{ r.name }}</strong>
          <small class="muted" style="display:block;margin-top:0.25rem">
            {{ r.doneToday || 0 }} done · {{ r.pendingToday || 0 }} pending
          </small>
        </button>
      </div>

      <div class="ledger-head" style="margin-top:0.85rem">
        <div>
          <h2 style="font-size:1rem">Recent sales</h2>
        </div>
      </div>
      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>Visit</th>
              <th>Customer</th>
              <th>Helper</th>
              <th>Amount</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in summary.recentSales" :key="row.id">
              <td>{{ row.visitNo }}</td>
              <td>
                <span class="person-cell">
                  <PersonAvatar
                    type="customer"
                    v-bind="customerPerson(row)"
                    :detail-to="{ name: 'billing', query: { customerId: row.customerId } }"
                    detail-label="Open billing"
                    size="sm"
                  />
                  <span>{{ row.customerName }}</span>
                </span>
              </td>
              <td>
                <span class="person-cell">
                  <PersonAvatar
                    type="employee"
                    kind="user"
                    v-bind="helperPerson(row)"
                    :detail-to="row.helperId ? { name: 'employees' } : null"
                    detail-label="Open employees"
                    size="sm"
                  />
                  <span>{{ row.helperName }}</span>
                </span>
              </td>
              <td>{{ inr(row.amount) }}</td>
              <td>{{ row.status }}</td>
            </tr>
            <tr v-if="!summary.recentSales?.length">
              <td colspan="5">No sales yet</td>
            </tr>
          </tbody>
        </table>
      </div>
      <p class="muted" style="margin-top:0.65rem">
        <a href="#" @click.prevent="router.push({ name: 'sales' })">Open full sales ledger →</a>
      </p>
    </template>
  </div>
</template>

<style scoped>
.person-cell {
  display: inline-flex;
  align-items: center;
  gap: 0.45rem;
}
</style>
