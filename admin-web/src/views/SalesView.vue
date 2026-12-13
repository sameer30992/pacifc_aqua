<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '@/api/http'
import CustomerCardChip from '@/components/CustomerCardChip.vue'
import CustomerSuggestField from '@/components/CustomerSuggestField.vue'
import HelperSuggestField from '@/components/HelperSuggestField.vue'
import IosDateRangeField from '@/components/IosDateRangeField.vue'
import IosSelectField from '@/components/IosSelectField.vue'
import PersonAvatar from '@/components/PersonAvatar.vue'
import ProductQtyPills from '@/components/ProductQtyPills.vue'
import TablePager from '@/components/TablePager.vue'
import { useCustomersStore } from '@/stores/customers'
import { useHelpersStore } from '@/stores/helpers'
import { useProductsStore } from '@/stores/products'
import { dayRangeParams } from '@/utils/dateRange'
import { productIcon } from '@/utils/productIcon'

const router = useRouter()
const customersStore = useCustomersStore()
const helpersStore = useHelpersStore()
const productsStore = useProductsStore()
const rows = ref([])
const total = ref(0)
const totalPages = ref(0)
const loading = ref(true)
const error = ref('')
const products = computed(() => productsStore.list)
const summary = ref({
  purchasedQty: 0,
  amountPaid: 0,
  soldQty: 0,
  income: 0,
  cogs: 0,
  margin: 0,
})
const purchases = ref([])
/** @type {import('vue').Ref<'visits' | 'purchases'>} */
const listTab = ref('visits')
const purchasePage = ref(0)
let searchTimer = null

function usesBox(unit) {
  const u = String(unit || '').trim().toLowerCase()
  return u === 'bottle' || u === 'pouch'
}

function qtyLabel(p) {
  const n = Number(p.qty) || 0
  if (usesBox(p.productUnit) || (p.caseQty && p.caseQty > 1)) {
    return `${n} boxes`
  }
  return String(n)
}

function formatPurchaseWhen(iso) {
  const d = new Date(iso)
  return d.toLocaleDateString('en-IN', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  })
}

function customerPerson(v) {
  const c = customersStore.byId(v.customerId)
  return {
    name: c?.name || v.customerName || '',
    photo: c?.avatarPath || v.customerAvatarPath || '',
    phone: c?.phone || v.customerPhone || '',
    address: c?.cityArea || v.customerArea || '',
    cardNo: c?.cardNo || v.customerCardNo || '',
    balance: c?.outstanding,
  }
}

function helperPerson(v) {
  const h = helpersStore.byId(v.helperId)
  return {
    name: h?.name || v.helperName || '',
    photo: h?.avatarPath || v.helperAvatarPath || '',
    phone: h?.phone || '',
    email: h?.email || '',
    role: h?.role || '',
  }
}

function todayIso() {
  const d = new Date()
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function monthStartIso() {
  const d = new Date()
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  return `${y}-${m}-01`
}

const filters = reactive({
  from: monthStartIso(),
  to: todayIso(),
  q: '',
  status: '',
  helperId: '',
  productId: '',
  page: 0,
})

const pageSize = ref(25)
const pageSizeOptions = [10, 25, 50, 100]

const productOptions = computed(() => [
  { value: '', label: 'All products' },
  ...products.value.map((p) => ({
    value: p.id,
    label: p.name,
    sub: p.defaultRate != null ? `₹${p.defaultRate}` : '',
    image: productIcon(p),
  })),
])

function inr(n) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(n || 0)
}

function formatClock(d) {
  return d.toLocaleTimeString('en-IN', {
    hour: 'numeric',
    minute: '2-digit',
    hour12: true,
  }).toLowerCase()
}

function formatWhen(v) {
  const d = new Date(v.visitAt)
  const day = d.toLocaleDateString('en-IN', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  })
  return { day, time: formatClock(d) }
}

function modeLabel(mode) {
  const map = {
    CASH: 'Cash',
    UPI: 'UPI',
    BANK: 'Bank',
    CREDIT: 'Credit',
  }
  return map[mode] || mode || '—'
}

function rowTone(status) {
  if (status === 'PARTIAL') return 'is-partial'
  if (status === 'PENDING') return 'is-pending'
  return ''
}

function paidClass(n) {
  return Number(n) > 0 ? 'bill-amt-paid' : ''
}

function balanceClass(n) {
  const v = Number(n) || 0
  if (v > 0) return 'bill-amt-balance'
  if (v < 0) return 'bill-amt-credit'
  return 'bill-amt-clear'
}

const purchaseTotal = computed(() => purchases.value.length)

const purchaseTotalPages = computed(() => {
  if (!purchaseTotal.value) return 0
  return Math.ceil(purchaseTotal.value / pageSize.value)
})

const pagedPurchases = computed(() => {
  const start = purchasePage.value * pageSize.value
  return purchases.value.slice(start, start + pageSize.value)
})

const pagerLabel = computed(() => {
  if (listTab.value === 'purchases') {
    if (loading.value) return 'Loading stock purchases…'
    if (!purchaseTotal.value) return 'No stock purchases in this period'
    const start = purchasePage.value * pageSize.value + 1
    const end = Math.min((purchasePage.value + 1) * pageSize.value, purchaseTotal.value)
    return `Showing ${start}–${end} of ${purchaseTotal.value} stock purchases`
  }
  if (loading.value) return 'Loading P&S entries…'
  if (!total.value) return 'No P&S entries match filters'
  const start = filters.page * pageSize.value + 1
  const end = Math.min((filters.page + 1) * pageSize.value, total.value)
  return `Showing ${start}–${end} of ${total.value} P&S entries`
})

const activePage = computed(() =>
  listTab.value === 'purchases' ? purchasePage.value : filters.page,
)

const activeTotalPages = computed(() =>
  listTab.value === 'purchases' ? purchaseTotalPages.value : totalPages.value,
)

async function loadCatalog() {
  await Promise.all([helpersStore.ensureLoaded(), productsStore.ensureLoaded()])
}

function onCustomerQueryUpdate(v) {
  filters.q = v
  clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {
    filters.page = 0
    load()
  }, 280)
}

function selectCustomer(c) {
  filters.q = c.name || c.phone || ''
  filters.page = 0
  load()
}

function clearCustomerSearch() {
  filters.q = ''
  filters.page = 0
  load()
}

async function loadSummary(range) {
  const params = {
    from: range.from,
    to: range.to,
    productId: filters.productId || undefined,
  }
  const [sumRes, buyRes] = await Promise.all([
    http.get('/products/ps-summary', { params }),
    http.get('/products/purchases', { params }),
  ])
  summary.value = {
    purchasedQty: Number(sumRes.data?.purchasedQty) || 0,
    amountPaid: Number(sumRes.data?.amountPaid) || 0,
    soldQty: Number(sumRes.data?.soldQty) || 0,
    income: Number(sumRes.data?.income) || 0,
    cogs: Number(sumRes.data?.cogs) || 0,
    margin: Number(sumRes.data?.margin) || 0,
  }
  purchases.value = buyRes.data || []
  const maxPage = Math.max(0, Math.ceil(purchases.value.length / pageSize.value) - 1)
  if (purchasePage.value > maxPage) purchasePage.value = maxPage
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const range = dayRangeParams(filters.from, filters.to)
    const [{ data }] = await Promise.all([
      http.get('/visits', {
        params: {
          from: range.from,
          to: range.to,
          q: filters.q || undefined,
          status: filters.status || undefined,
          helperId: filters.helperId || undefined,
          productId: filters.productId || undefined,
          page: filters.page,
          size: pageSize.value,
        },
      }),
      loadSummary(range),
    ])
    rows.value = data.content || []
    total.value = data.totalElements || 0
    totalPages.value = data.totalPages || 0
  } catch (e) {
    error.value = e.response?.data?.message || 'Failed to load sales'
    rows.value = []
    total.value = 0
    totalPages.value = 0
    purchases.value = []
  } finally {
    loading.value = false
  }
}

function applyFilters() {
  filters.page = 0
  purchasePage.value = 0
  load()
}

function onPageSizeChange(n) {
  pageSize.value = n
  filters.page = 0
  purchasePage.value = 0
  load()
}

function prevPage() {
  if (listTab.value === 'purchases') {
    if (purchasePage.value <= 0) return
    purchasePage.value -= 1
    return
  }
  if (filters.page <= 0) return
  filters.page -= 1
  load()
}

function nextPage() {
  if (listTab.value === 'purchases') {
    if (purchasePage.value + 1 >= purchaseTotalPages.value) return
    purchasePage.value += 1
    return
  }
  if (filters.page + 1 >= totalPages.value) return
  filters.page += 1
  load()
}

function setListTab(tab) {
  listTab.value = tab
}

function openBilling(v) {
  router.push({ name: 'billing', query: { customerId: v.customerId } })
}

onMounted(async () => {
  await Promise.all([customersStore.ensureLoaded(), loadCatalog(), load()])
})
</script>

<template>
  <div class="screen active sales-page has-table-pager">
    <div class="ledger-head">
      <div>
        <h2>P&amp;S · Purchase &amp; sales</h2>
        <p class="muted">Stock buys + visits · margin = income − FIFO cost of units sold</p>
      </div>
      <div class="row-actions">
        <button type="button" class="btn btn-primary" @click="router.push({ name: 'billing' })">
          ＋ New visit
        </button>
      </div>
    </div>

    <div class="toolbar sales-toolbar">
      <label class="muted sales-toolbar-label">Find in big list</label>
      <IosDateRangeField
        v-model:from="filters.from"
        v-model:to="filters.to"
        aria-label="Date range"
        @change="applyFilters"
      />
      <CustomerSuggestField
        :model-value="filters.q"
        wrap-class="sales-search-wrap"
        input-class="sales-search"
        placeholder="Search name, phone, or area…"
        aria-label="Search customer"
        @update:model-value="onCustomerQueryUpdate"
        @select="selectCustomer"
        @clear="clearCustomerSearch"
        @enter="applyFilters"
      />
      <select v-model="filters.status" aria-label="Status" @change="applyFilters">
        <option value="">All statuses</option>
        <option value="PAID">Paid</option>
        <option value="PARTIAL">Partial</option>
        <option value="PENDING">Pending</option>
      </select>
      <HelperSuggestField
        v-model="filters.helperId"
        class="sales-helper-filter"
        wrap-class="sales-helper-filter-wrap"
        :helpers="helpersStore.list"
        placeholder="All helpers"
        aria-label="Helper"
        @change="applyFilters"
      />
      <IosSelectField
        v-model="filters.productId"
        class="sales-product-filter"
        searchable
        :options="productOptions"
        aria-label="Product filter"
        placeholder="All products"
        @change="applyFilters"
      />
    </div>

    <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>

    <div class="ps-margin-strip" aria-label="Purchase and margin summary">
      <div class="ps-margin-kpi">
        <span>Bought</span>
        <strong>{{ summary.purchasedQty }}</strong>
        <small>boxes / units</small>
      </div>
      <div class="ps-margin-kpi">
        <span>Paid</span>
        <strong>{{ inr(summary.amountPaid) }}</strong>
        <small>stock added</small>
      </div>
      <div class="ps-margin-kpi">
        <span>Sold</span>
        <strong>{{ summary.soldQty }}</strong>
        <small>given to customers</small>
      </div>
      <div class="ps-margin-kpi">
        <span>Income</span>
        <strong>{{ inr(summary.income) }}</strong>
        <small>visit totals</small>
      </div>
      <div class="ps-margin-kpi">
        <span>COGS</span>
        <strong>{{ inr(summary.cogs) }}</strong>
        <small>oldest stock first</small>
      </div>
      <div class="ps-margin-kpi is-margin">
        <span>Margin</span>
        <strong>{{ inr(summary.margin) }}</strong>
        <small>income − COGS</small>
      </div>
    </div>
    <p class="ps-margin-hint muted">
      Margin uses cost of units sold (FIFO), not the full amount paid for stock in this period.
    </p>

    <div class="ps-tabs" role="tablist" aria-label="Purchase and sales lists">
      <button
        type="button"
        role="tab"
        class="ps-tab"
        :class="{ active: listTab === 'visits' }"
        :aria-selected="listTab === 'visits' ? 'true' : 'false'"
        @click="setListTab('visits')"
      >
        Sales visits
        <span class="ps-tab-count">{{ total }}</span>
      </button>
      <button
        type="button"
        role="tab"
        class="ps-tab"
        :class="{ active: listTab === 'purchases' }"
        :aria-selected="listTab === 'purchases' ? 'true' : 'false'"
        @click="setListTab('purchases')"
      >
        Stock purchases
        <span class="ps-tab-count">{{ purchaseTotal }}</span>
      </button>
    </div>

    <p class="muted ps-tab-hint">
      <template v-if="listTab === 'visits'">
        Customer deliveries · Given / Empty back · collections
      </template>
      <template v-else>New stock you added · visible even before sales</template>
    </p>

    <div v-show="listTab === 'purchases'" class="ledger-table-wrap ps-purchase-table">
      <table>
        <thead>
          <tr>
            <th>Date</th>
            <th>Product</th>
            <th>Qty</th>
            <th>Buy / unit</th>
            <th>Amount paid</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="p in pagedPurchases" :key="p.id">
            <td>
              <span class="cell-stack">
                <strong>{{ formatPurchaseWhen(p.purchasedAt) }}</strong>
                <small>Stock in</small>
              </span>
            </td>
            <td>{{ p.productName }}</td>
            <td>{{ qtyLabel(p) }}</td>
            <td>{{ inr(p.unitCost) }}</td>
            <td>{{ inr(p.amountPaid) }}</td>
          </tr>
          <tr v-if="!pagedPurchases.length">
            <td colspan="5" class="muted" style="text-align:center;padding:1rem">
              No stock added in this period
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-show="listTab === 'visits'" class="ledger-table-wrap">
      <table>
        <thead>
          <tr>
            <th>Date / Time</th>
            <th>Customer / Mobile</th>
            <th>Helper</th>
            <th>Products</th>
            <th>Amount</th>
            <th>Paid</th>
            <th>Balance</th>
            <th>Mode</th>
          </tr>
        </thead>
        <tbody>
          <template v-if="loading">
            <tr v-for="n in 6" :key="`ps-skel-${n}`" class="orders-skel-row" aria-hidden="true">
              <td><span class="skel-line skel-line-sm" /><span class="skel-line skel-line-xs" /></td>
              <td>
                <span class="person-cell">
                  <span class="skel-av" />
                  <span class="skel-text">
                    <span class="skel-line skel-line-lg" />
                    <span class="skel-line skel-line-sm" />
                  </span>
                </span>
              </td>
              <td>
                <span class="person-cell">
                  <span class="skel-av skel-av-xs" />
                  <span class="skel-line skel-line-sm" />
                </span>
              </td>
              <td>
                <span class="order-prods">
                  <span class="skel-chip" />
                  <span class="skel-chip" />
                </span>
              </td>
              <td><span class="skel-line skel-line-sm" /></td>
              <td><span class="skel-line skel-line-sm" /></td>
              <td><span class="skel-line skel-line-sm" /></td>
              <td><span class="skel-line skel-line-xs" /></td>
            </tr>
          </template>
          <template v-else>
            <tr
              v-for="v in rows"
              :key="v.id"
              class="tap-row"
              :class="rowTone(v.paymentStatus)"
              @click="openBilling(v)"
            >
              <td>
                <span class="cell-stack">
                  <strong>{{ formatWhen(v).day }}</strong>
                  <small>{{ formatWhen(v).time }}</small>
                </span>
              </td>
              <td>
                <span class="person-cell">
                  <PersonAvatar
                    type="customer"
                    v-bind="customerPerson(v)"
                    :detail-to="{ name: 'billing', query: { customerId: v.customerId } }"
                    detail-label="Open billing"
                    size="sm"
                  />
                  <span class="person-cell-name-row">
                    <strong>{{ v.customerName }}</strong>
                    <CustomerCardChip :card-no="v.customerCardNo" />
                  </span>
                </span>
              </td>
              <td>
                <span class="person-cell">
                  <PersonAvatar
                    type="employee"
                    kind="user"
                    v-bind="helperPerson(v)"
                    :detail-to="v.helperId ? { name: 'employees' } : null"
                    detail-label="Open employees"
                    size="sm"
                  />
                  <span>{{ v.helperName || '—' }}</span>
                </span>
              </td>
              <td>
                <ProductQtyPills :visit="v" :products="products" tip />
              </td>
              <td>{{ inr(v.amountTotal) }}</td>
              <td :class="paidClass(v.amountPaid)">{{ inr(v.amountPaid) }}</td>
              <td :class="balanceClass(v.balance)">{{ inr(v.balance) }}</td>
              <td>{{ modeLabel(v.paymentMode) }}</td>
            </tr>
            <tr v-if="!rows.length">
              <td colspan="8" class="muted" style="text-align:center;padding:1.2rem">
                No visits match filters
              </td>
            </tr>
          </template>
        </tbody>
      </table>
    </div>

    <TablePager
      :label="pagerLabel"
      :page="activePage"
      :total-pages="activeTotalPages"
      :page-size="pageSize"
      :page-size-options="pageSizeOptions"
      :disabled="loading"
      @prev="prevPage"
      @next="nextPage"
      @change-size="onPageSizeChange"
    />
  </div>
</template>

<style scoped>
.ps-tabs {
  display: inline-flex;
  align-items: center;
  gap: 0.25rem;
  padding: 0.22rem;
  margin: 0.15rem 0 0.45rem;
  border-radius: 999px;
  border: 1px solid rgba(124, 108, 240, 0.14);
  background: rgba(255, 255, 255, 0.72);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.8);
}

.ps-tab {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  border: 0;
  background: transparent;
  border-radius: 999px;
  padding: 0.42rem 0.85rem;
  font-size: 0.78rem;
  font-weight: 700;
  color: var(--muted, #6b6280);
  cursor: pointer;
  line-height: 1.2;
}

.ps-tab.active {
  color: #fff;
  background: linear-gradient(135deg, var(--primary, #7c6cf0), #8b7cf5);
  box-shadow: 0 6px 14px rgba(124, 108, 240, 0.28);
}

.ps-tab-count {
  min-width: 1.35rem;
  padding: 0.08rem 0.38rem;
  border-radius: 999px;
  font-size: 0.68rem;
  font-weight: 750;
  background: rgba(30, 41, 59, 0.08);
  color: inherit;
}

.ps-tab.active .ps-tab-count {
  background: rgba(255, 255, 255, 0.22);
}

.ps-tab-hint {
  margin: 0 0 0.55rem;
  font-size: 0.72rem;
}
</style>
