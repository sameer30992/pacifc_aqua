<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import http from '@/api/http'
import AppConfirmDialog from '@/components/AppConfirmDialog.vue'
import CustomerCardChip from '@/components/CustomerCardChip.vue'
import IosSelectField from '@/components/IosSelectField.vue'
import PersonAvatar from '@/components/PersonAvatar.vue'
import TablePager from '@/components/TablePager.vue'
import { customerInitials, avatarTone } from '@/utils/avatar'
import { useCustomersStore } from '@/stores/customers'
import { apiErrorMessage } from '@/utils/apiError'
import { MAX_IMAGE_LABEL, readImageAsDataUrl } from '@/utils/imageUpload'
import { productIcon } from '@/utils/productIcon'

const router = useRouter()
const customersStore = useCustomersStore()
const rows = ref([])
const loading = ref(true)
const total = ref(0)
const totalPages = ref(0)
const error = ref('')
const showForm = ref(false)
const photoPreview = ref('')
const openMenuId = ref(null)
const menuPos = ref({ top: 0, left: 0 })
const confirmState = reactive({
  open: false,
  title: 'Remove customer',
  message: '',
  customer: null,
})
let searchTimer = null

const filters = reactive({
  q: '',
  balance: 'all',
  page: 0,
  sortBy: 'name',
  sortDir: 'asc',
})
const pageSize = ref(25)
const pageSizeOptions = [10, 25, 50, 100]

const form = reactive({
  id: null,
  name: '',
  phone: '',
  cityArea: '',
  type: 'RETAIL',
  avatarPath: '',
})
const products = ref([])
const dailyLines = ref([]) // { uid, productId, productName, qty }
const showDailyPicker = ref(false)
const dailyPickSelected = ref(new Set())
let dailyLineUid = 0

const typeOptions = [
  { value: 'DEALER', label: 'Dealer' },
  { value: 'RETAIL', label: 'Retail' },
  { value: 'INSTITUTION', label: 'Institution' },
]

const pagerLabel = computed(() => {
  if (loading.value) return 'Loading customers…'
  if (!total.value) return 'No customers match filters'
  const from = filters.page * pageSize.value + 1
  const to = Math.min((filters.page + 1) * pageSize.value, total.value)
  return `Showing ${from}–${to} of ${total.value}`
})

function inr(n) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(n || 0)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const { data } = await http.get('/customers', {
      params: {
        q: filters.q.trim() || undefined,
        balance: filters.balance === 'all' ? undefined : filters.balance,
        page: filters.page,
        size: pageSize.value,
        sortBy: filters.sortBy,
        sortDir: filters.sortDir,
      },
    })
    rows.value = data.content || []
    total.value = data.totalElements || 0
    totalPages.value = data.totalPages || 0
  } catch (e) {
    error.value = e.response?.data?.message || 'Failed to load customers'
    rows.value = []
    total.value = 0
    totalPages.value = 0
  } finally {
    loading.value = false
  }
}

function applySearch() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {
    filters.page = 0
    load()
  }, 280)
}

function onBalanceChange() {
  filters.page = 0
  load()
}

function onPageSizeChange(n) {
  if (n != null) pageSize.value = Number(n) || pageSize.value
  filters.page = 0
  load()
}

function toggleSort(column, defaultDir = 'asc') {
  if (filters.sortBy !== column) {
    filters.sortBy = column
    filters.sortDir = defaultDir
  } else {
    filters.sortDir = filters.sortDir === 'asc' ? 'desc' : 'asc'
  }
  filters.page = 0
  load()
}

function sortClass(column) {
  return {
    'is-active': filters.sortBy === column,
    'is-asc': filters.sortBy === column && filters.sortDir === 'asc',
    'is-desc': filters.sortBy === column && filters.sortDir === 'desc',
  }
}

function formatAdded(iso) {
  if (!iso) return '—'
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return '—'
  return new Intl.DateTimeFormat('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  }).format(d)
}

function prevPage() {
  if (filters.page <= 0) return
  filters.page -= 1
  load()
}

function nextPage() {
  if (filters.page + 1 >= totalPages.value) return
  filters.page += 1
  load()
}

const openMenuCustomer = computed(() => {
  if (openMenuId.value == null) return null
  return rows.value.find((c) => c.id === openMenuId.value) || null
})

function placeMenu(event) {
  const btn = event?.currentTarget
  if (!btn) return
  const r = btn.getBoundingClientRect()
  const panelW = 168
  const panelH = 140
  let left = r.right - panelW
  if (left < 8) left = 8
  if (left + panelW > window.innerWidth - 8) left = window.innerWidth - panelW - 8
  let top = r.bottom + 6
  if (top + panelH > window.innerHeight - 8) {
    top = Math.max(8, r.top - panelH - 6)
  }
  menuPos.value = { top, left }
}

function toggleMenu(id, event) {
  event?.stopPropagation()
  if (openMenuId.value === id) {
    openMenuId.value = null
    return
  }
  placeMenu(event)
  openMenuId.value = id
}

function closeMenus() {
  openMenuId.value = null
}

function onDocPointer(e) {
  if (!openMenuId.value) return
  const t = e.target
  if (t?.closest?.('.order-menu, .order-menu-panel')) return
  closeMenus()
}

function closeForm() {
  showForm.value = false
  error.value = ''
  resetDailyPicker()
}

async function ensureProducts() {
  if (products.value.length) return
  try {
    const { data } = await http.get('/products', { params: { activeOnly: true } })
    products.value = data || []
  } catch {
    products.value = []
  }
}

async function loadDailyLines(customerId) {
  dailyLines.value = []
  if (!customerId) return
  try {
    const { data } = await http.get(`/rollings/customers/${customerId}/daily-lines`)
    dailyLines.value = (data || []).map((l) => ({
      uid: `dl${++dailyLineUid}`,
      productId: l.productId,
      productName: l.productName || '',
      qty: Math.max(1, Number(l.qty) || 1),
    }))
  } catch {
    dailyLines.value = []
  }
}

const availableDailyProducts = computed(() =>
  products.value.filter((p) => !dailyLines.value.some((l) => Number(l.productId) === Number(p.id))),
)

const dailyAddLabel = computed(() =>
  dailyLines.value.length ? '＋ Add another product' : '＋ Add product',
)

function productById(id) {
  return products.value.find((p) => Number(p.id) === Number(id)) || null
}

function dailyProductLabel(line) {
  const p = productById(line.productId)
  return p?.name || line.productName || `#${line.productId}`
}

function dailyProductImage(line) {
  const p = productById(line.productId)
  return productIcon(p || { name: line.productName || dailyProductLabel(line) })
}

function stepDailyQty(line, delta) {
  line.qty = Math.max(1, Number(line.qty || 1) + delta)
}

function removeDailyLine(uid) {
  dailyLines.value = dailyLines.value.filter((l) => l.uid !== uid)
}

function toggleDailyPicker() {
  if (!availableDailyProducts.value.length) return
  showDailyPicker.value = !showDailyPicker.value
  if (showDailyPicker.value) dailyPickSelected.value = new Set()
}

function toggleDailyPick(id) {
  if (dailyLines.value.some((l) => Number(l.productId) === Number(id))) return
  const next = new Set(dailyPickSelected.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  dailyPickSelected.value = next
}

function cancelDailyPick() {
  dailyPickSelected.value = new Set()
  showDailyPicker.value = false
}

function confirmDailyPick() {
  ;[...dailyPickSelected.value].forEach((productId) => {
    if (dailyLines.value.some((l) => Number(l.productId) === Number(productId))) return
    const p = productById(productId)
    dailyLines.value.push({
      uid: `dl${++dailyLineUid}`,
      productId,
      productName: p?.name || '',
      qty: 1,
    })
  })
  dailyPickSelected.value = new Set()
  showDailyPicker.value = false
}

function resetDailyPicker() {
  showDailyPicker.value = false
  dailyPickSelected.value = new Set()
}

function openCreate() {
  closeMenus()
  Object.assign(form, {
    id: null,
    name: '',
    phone: '',
    cityArea: '',
    type: 'RETAIL',
    avatarPath: '',
  })
  photoPreview.value = ''
  dailyLines.value = []
  resetDailyPicker()
  ensureProducts()
  showForm.value = true
}

async function openEdit(c) {
  closeMenus()
  Object.assign(form, {
    id: c.id,
    name: c.name,
    phone: c.phone || '',
    cityArea: c.cityArea || '',
    type: c.type,
    avatarPath: c.avatarPath || '',
  })
  photoPreview.value = c.avatarPath || ''
  resetDailyPicker()
  await ensureProducts()
  await loadDailyLines(c.id)
  showForm.value = true
}

function openBilling(c) {
  closeMenus()
  router.push({ name: 'billing', query: { customerId: c.id } })
}

function onPhoneInput(ev) {
  form.phone = String(ev.target.value || '')
    .replace(/\D/g, '')
    .slice(0, 10)
}

async function onPhotoFile(e) {
  const input = e.target
  const file = input?.files?.[0]
  if (!file) return
  error.value = ''
  try {
    const dataUrl = await readImageAsDataUrl(file)
    photoPreview.value = dataUrl
    form.avatarPath = dataUrl
  } catch (err) {
    error.value = err?.message || `Image must be under ${MAX_IMAGE_LABEL}`
    photoPreview.value = ''
    form.avatarPath = ''
  } finally {
    if (input) input.value = ''
  }
}

function clearPhoto() {
  photoPreview.value = ''
  form.avatarPath = ''
}

async function save() {
  error.value = ''
  try {
    const payload = {
      name: form.name,
      phone: form.phone,
      cityArea: form.cityArea,
      type: form.type,
      avatarPath: form.avatarPath || null,
    }
    let customerId = form.id
    if (form.id) {
      const { data } = await http.put(`/customers/${form.id}`, payload)
      customersStore.upsert(data)
      customerId = data.id
    } else {
      const { data } = await http.post('/customers', payload)
      customersStore.upsert(data)
      customerId = data.id
    }
    if (customerId) {
      await http.put(`/rollings/customers/${customerId}/daily-lines`, {
        lines: dailyLines.value
          .filter((l) => l.productId && Number(l.qty) > 0)
          .map((l) => ({ productId: Number(l.productId), qty: Number(l.qty) })),
      })
    }
    showForm.value = false
    await load()
    customersStore.refreshIfStale({ force: true }).catch(() => {})
  } catch (e) {
    error.value = apiErrorMessage(e, 'Save failed')
  }
}

function customerLabel(c) {
  const name = String(c?.name || '').trim()
  return name || '(unnamed)'
}

function askRemove(c) {
  closeMenus()
  confirmState.customer = c
  confirmState.title = 'Remove customer?'
  confirmState.message = `Remove ${customerLabel(c)} from the list?\nThis cannot be undone.`
  confirmState.open = true
}

async function confirmRemove() {
  const c = confirmState.customer
  confirmState.open = false
  confirmState.customer = null
  if (!c) return
  error.value = ''
  try {
    await http.delete(`/customers/${c.id}`)
    customersStore.remove(c.id)
    await load()
    customersStore.refreshIfStale({ force: true }).catch(() => {})
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not remove customer')
  }
}

watch(() => filters.q, applySearch)

onMounted(() => {
  document.addEventListener('pointerdown', onDocPointer, true)
  window.addEventListener('scroll', closeMenus, true)
  window.addEventListener('resize', closeMenus)
  load()
})

onBeforeUnmount(() => {
  document.removeEventListener('pointerdown', onDocPointer, true)
  window.removeEventListener('scroll', closeMenus, true)
  window.removeEventListener('resize', closeMenus)
})
</script>

<template>
  <div class="screen active customers-dense has-table-pager">
    <div class="ledger-head">
      <div>
        <h2>Customers</h2>
        <p class="muted">Masters · outstanding from ledger</p>
      </div>
      <button type="button" class="btn btn-primary" @click="openCreate">+ Add customer</button>
    </div>

    <div class="toolbar customers-toolbar">
      <div class="cust-search customers-search">
        <input
          v-model="filters.q"
          type="search"
          placeholder="Search by name or mobile…"
          aria-label="Search customers"
          @keyup.enter="filters.page = 0; load()"
        />
      </div>
      <select
        v-model="filters.balance"
        aria-label="Balance filter"
        @change="onBalanceChange"
      >
        <option value="all">All customers</option>
        <option value="with">With balance</option>
        <option value="none">No balance</option>
      </select>
    </div>

    <p v-if="error && !showForm" class="form-banner-error" role="alert">{{ error }}</p>
    <p class="muted customers-hint">{{ loading ? 'Loading…' : pagerLabel }}</p>
    <div class="table-wrap">
      <table class="data-table" id="customerTable">
        <thead>
          <tr>
            <th>
              <button
                type="button"
                class="th-sort"
                :class="sortClass('name')"
                aria-label="Sort by name"
                @click="toggleSort('name', 'asc')"
              >
                <span>Name</span>
                <span class="th-sort-arrows" aria-hidden="true">
                  <span class="th-sort-up">▲</span>
                  <span class="th-sort-down">▼</span>
                </span>
              </button>
            </th>
            <th>Phone</th>
            <th>Area / City</th>
            <th>Type</th>
            <th>
              <button
                type="button"
                class="th-sort"
                :class="sortClass('createdAt')"
                aria-label="Sort by date added"
                @click="toggleSort('createdAt', 'desc')"
              >
                <span>Date added</span>
                <span class="th-sort-arrows" aria-hidden="true">
                  <span class="th-sort-up">▲</span>
                  <span class="th-sort-down">▼</span>
                </span>
              </button>
            </th>
            <th>
              <button
                type="button"
                class="th-sort"
                :class="sortClass('outstanding')"
                aria-label="Sort by outstanding"
                @click="toggleSort('outstanding', 'desc')"
              >
                <span>Outstanding</span>
                <span class="th-sort-arrows" aria-hidden="true">
                  <span class="th-sort-up">▲</span>
                  <span class="th-sort-down">▼</span>
                </span>
              </button>
            </th>
            <th class="order-menu-cell" aria-label="Actions"></th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="7">Loading customers…</td>
          </tr>
          <template v-else>
            <tr v-for="c in rows" :key="c.id">
              <td>
                <span class="person-cell">
                  <PersonAvatar
                    type="customer"
                    :name="c.name"
                    :photo="c.avatarPath"
                    :phone="c.phone"
                    :address="c.cityArea"
                    :card-no="c.cardNo"
                    :balance="c.outstanding"
                    :detail-to="{ name: 'billing', query: { customerId: c.id } }"
                    detail-label="Open billing"
                    size="sm"
                  />
                  <span class="person-cell-name-row">
                    <span>{{ c.name }}</span>
                    <CustomerCardChip :card-no="c.cardNo" />
                  </span>
                </span>
              </td>
              <td>{{ c.phone || '—' }}</td>
              <td class="cust-area-cell">
                <span class="cust-area-text" :title="c.cityArea || ''">
                  {{ c.cityArea || '—' }}
                </span>
              </td>
              <td>{{ c.type }}</td>
              <td class="cust-added-cell">{{ formatAdded(c.createdAt) }}</td>
              <td>{{ inr(c.outstanding) }}</td>
              <td class="order-menu-cell">
                <div class="order-menu" @click.stop>
                  <button
                    type="button"
                    class="order-menu-btn"
                    aria-label="Customer actions"
                    :aria-expanded="openMenuId === c.id ? 'true' : 'false'"
                    @click="toggleMenu(c.id, $event)"
                  >
                    <span class="order-menu-dots" aria-hidden="true" />
                  </button>
                </div>
              </td>
            </tr>
            <tr v-if="!rows.length">
              <td colspan="7">No customers yet</td>
            </tr>
          </template>
        </tbody>
      </table>
    </div>

    <TablePager
      :label="pagerLabel"
      :page="filters.page"
      :total-pages="totalPages"
      :page-size="pageSize"
      :page-size-options="pageSizeOptions"
      :disabled="loading"
      @prev="prevPage"
      @next="nextPage"
      @change-size="onPageSizeChange"
    />

    <Teleport to="body">
      <div
        v-if="openMenuCustomer"
        class="order-menu-panel order-menu-panel-float"
        role="menu"
        :style="{ top: `${menuPos.top}px`, left: `${menuPos.left}px` }"
        @click.stop
      >
        <button type="button" role="menuitem" @click="openEdit(openMenuCustomer)">
          <span class="omi omi-edit" aria-hidden="true" />
          Edit
        </button>
        <button type="button" role="menuitem" @click="openBilling(openMenuCustomer)">
          <span class="omi omi-billing" aria-hidden="true" />
          Billing
        </button>
        <button type="button" role="menuitem" class="is-danger" @click="askRemove(openMenuCustomer)">
          <span class="omi omi-trash" aria-hidden="true" />
          Remove
        </button>
      </div>
    </Teleport>

    <AppConfirmDialog
      :open="confirmState.open"
      :title="confirmState.title"
      :message="confirmState.message"
      confirm-label="Remove"
      cancel-label="Keep"
      danger
      @confirm="confirmRemove"
      @cancel="confirmState.open = false"
    />

    <Teleport to="body">
      <div v-if="showForm" class="bill-modal customer-form-modal">
        <div class="bill-modal-backdrop" @click="closeForm" />
        <div
          class="bill-modal-panel customer-form-panel"
          role="dialog"
          aria-modal="true"
          aria-labelledby="customerFormTitle"
        >
          <div class="customer-form-head">
            <div class="customer-form-head-copy">
              <h3 id="customerFormTitle">{{ form.id ? 'Edit customer' : 'Add customer' }}</h3>
              <p class="muted customer-form-sub">
                {{ form.id ? 'Update details, photo & standing daily lines' : 'Name required · photo optional' }}
              </p>
            </div>
            <button type="button" class="modal-close-btn" aria-label="Close" @click="closeForm">×</button>
          </div>

          <div class="customer-form-body">
            <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>

            <div class="profile-photo-field">
              <label>Profile picture</label>
              <div class="profile-photo-row">
                <div
                  class="profile-photo-preview"
                  :class="photoPreview ? 'has-img' : `pa-tone-${avatarTone(form.name)}`"
                  aria-hidden="true"
                >
                  <img v-if="photoPreview" :src="photoPreview" alt="" />
                  <template v-else>{{ customerInitials(form.name) }}</template>
                </div>
                <div class="profile-photo-actions">
                  <p class="muted">Optional · max {{ MAX_IMAGE_LABEL }} · billing, orders &amp; lists</p>
                  <input ref="custPhotoFile" type="file" accept="image/*" hidden @change="onPhotoFile" />
                  <button type="button" class="btn btn-ghost btn-sm" @click="$refs.custPhotoFile.click()">
                    Choose photo
                  </button>
                  <button v-if="photoPreview" type="button" class="btn btn-ghost btn-sm" @click="clearPhoto">
                    Remove
                  </button>
                </div>
              </div>
            </div>

            <div class="form-grid two">
              <div class="form-field">
                <label>Name <span class="req">*</span></label>
                <input v-model="form.name" type="text" placeholder="Shop / farm name" />
              </div>
              <div class="form-field">
                <label>Phone</label>
                <input
                  :value="form.phone"
                  type="tel"
                  inputmode="numeric"
                  maxlength="10"
                  placeholder="10-digit"
                  @input="onPhoneInput"
                />
              </div>
              <div class="form-field">
                <label>City / Area</label>
                <input v-model="form.cityArea" type="text" placeholder="Raipur" />
              </div>
              <div class="form-field">
                <label>Type</label>
                <IosSelectField
                  v-model="form.type"
                  :options="typeOptions"
                  aria-label="Customer type"
                  placeholder="Select type"
                />
              </div>
            </div>

            <div class="order-products-block customer-daily-block">
              <div class="dm-head">
                <label style="margin:0">Standing daily lines</label>
                <span class="dm-bill">Lines <span>{{ dailyLines.length }}</span></span>
              </div>
              <p class="field-hint customer-daily-hint">
                Used on Standard Daily Rolling stops · day orders auto-merge on top
              </p>

              <div v-if="dailyLines.length" class="dm-cols order-dm-cols">
                <span class="dm-col-label dm-col-prod"><strong>Product</strong></span>
                <span class="dm-col-label"><strong>Qty</strong></span>
                <span class="dm-col-del" aria-hidden="true" />
              </div>

              <div
                v-for="line in dailyLines"
                :key="line.uid"
                class="dm-row order-prod-line"
              >
                <div class="dm-prod">
                  <span class="dm-prod-media">
                    <img class="mobile-prod-icon" :src="dailyProductImage(line)" alt="" />
                  </span>
                  <span class="dm-prod-name">
                    {{ dailyProductLabel(line) }}
                    <small>₹{{ productById(line.productId)?.defaultRate ?? 0 }}</small>
                  </span>
                </div>
                <div class="dm-qty">
                  <div class="stepper">
                    <button type="button" @click="stepDailyQty(line, -1)">−</button>
                    <strong
                      class="stepper-val"
                      :aria-label="`${dailyProductLabel(line)} qty`"
                    >{{ line.qty }}</strong>
                    <button type="button" @click="stepDailyQty(line, 1)">+</button>
                  </div>
                </div>
                <button
                  type="button"
                  class="line-remove"
                  title="Remove product"
                  :aria-label="`Remove ${dailyProductLabel(line)}`"
                  @click="removeDailyLine(line.uid)"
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

              <p v-if="!dailyLines.length" class="add-bill-empty">
                No standing products yet · tap below to add
              </p>

              <button
                v-if="availableDailyProducts.length && !showDailyPicker"
                type="button"
                class="btn btn-ghost btn-sm add-prod-btn"
                @click="toggleDailyPicker"
              >
                {{ dailyAddLabel }}
              </button>

              <div v-if="showDailyPicker" class="prod-picker">
                <div class="prod-picker-head">
                  <p class="prod-picker-label">Tap to add products</p>
                  <span class="prod-picker-count">{{ dailyLines.length }} on list</span>
                </div>
                <div class="prod-picker-grid">
                  <button
                    v-for="p in products"
                    :key="p.id"
                    type="button"
                    class="prod-pick"
                    :class="{
                      'is-selected': dailyPickSelected.has(p.id),
                      'is-used': dailyLines.some((l) => Number(l.productId) === Number(p.id)),
                    }"
                    :disabled="dailyLines.some((l) => Number(l.productId) === Number(p.id))"
                    @click="toggleDailyPick(p.id)"
                  >
                    <span class="prod-pick-check" aria-hidden="true">
                      <svg viewBox="0 0 24 24" aria-hidden="true">
                        <path
                          fill="none"
                          stroke="currentColor"
                          stroke-width="3"
                          stroke-linecap="round"
                          stroke-linejoin="round"
                          d="M5 13l4 4L19 7"
                        />
                      </svg>
                    </span>
                    <img class="mobile-prod-icon" :src="productIcon(p)" alt="" />
                    <strong>{{ p.name }}</strong>
                    <span>₹{{ p.defaultRate }}</span>
                  </button>
                </div>
                <div class="prod-picker-actions">
                  <button type="button" class="btn btn-ghost btn-sm" @click="cancelDailyPick">Cancel</button>
                  <button type="button" class="btn btn-primary btn-sm" @click="confirmDailyPick">
                    {{ dailyPickSelected.size ? 'Done' : 'Close' }}
                  </button>
                </div>
              </div>
            </div>

            <div class="form-actions">
              <button type="button" class="btn btn-ghost" @click="closeForm">Cancel</button>
              <button type="button" class="btn btn-primary" @click="save">Save customer</button>
            </div>
          </div>
        </div>
      </div>
    </Teleport>
  </div>
</template>

<style scoped>
.customer-form-panel {
  width: min(520px, 96vw);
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

.customer-form-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 0.75rem;
  flex-shrink: 0;
  padding: 0.9rem 1rem 0.75rem;
  border-bottom: 1px solid rgba(124, 108, 240, 0.12);
  background: #fff;
}

.customer-form-head-copy {
  min-width: 0;
}

.customer-form-head h3 {
  margin: 0;
  font-size: 1.05rem;
  font-weight: 800;
  color: var(--ink, #1e1a2e);
  line-height: 1.25;
}

.customer-form-sub {
  margin: 0.28rem 0 0;
  font-size: 0.75rem;
  line-height: 1.35;
}

.customer-form-head .modal-close-btn {
  margin-top: 0.05rem;
}

.customer-form-body {
  margin: 0;
  padding: 0.85rem 1rem 1rem;
  overflow: auto;
  min-height: 0;
  flex: 1;
  border: 0;
  border-radius: 0;
  box-shadow: none;
  background: #fff;
}

.customer-form-body .profile-photo-field {
  margin: 0 0 0.75rem;
}

.customer-daily-block {
  margin-top: 0.7rem;
  padding: 0.55rem 0.6rem 0.6rem;
  border: 1px solid var(--glass-border, rgba(124, 108, 240, 0.14));
  border-radius: 0.7rem;
  background: rgba(255, 255, 255, 0.7);
}

.customer-daily-block .dm-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
}

.customer-daily-block .dm-bill {
  font-size: 0.72rem;
  font-weight: 700;
  color: var(--muted, #6b6280);
}

.customer-daily-block .dm-bill span {
  color: var(--primary, #7c6cf0);
  font-weight: 800;
}

.customer-daily-hint {
  margin: 0.2rem 0 0.45rem;
  font-size: 0.72rem;
}

.customer-daily-block .dm-cols,
.customer-daily-block .dm-row.order-prod-line {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 6.75rem 1.85rem;
  gap: 0.35rem;
  width: 100%;
  align-items: center;
}

.customer-daily-block .dm-cols {
  margin-bottom: 0.1rem;
}

.customer-daily-block .dm-col-label {
  display: flex;
  flex-direction: column;
  font-size: 0.62rem;
  color: var(--muted, #6b6280);
}

.customer-daily-block .dm-col-label:not(.dm-col-prod) {
  justify-self: center;
  text-align: center;
}

.customer-daily-block .dm-row.order-prod-line {
  padding: 0.35rem 0;
  border-top: 1px solid rgba(124, 108, 240, 0.1);
}

.customer-daily-block .dm-prod {
  display: flex;
  align-items: center;
  gap: 0.4rem;
  min-width: 0;
}

.customer-daily-block .dm-prod-name {
  display: flex;
  flex-direction: column;
  gap: 0.05rem;
  font-size: 0.72rem;
  font-weight: 800;
  color: var(--deep, #1e1a2e);
  line-height: 1.15;
  min-width: 0;
}

.customer-daily-block .dm-prod-name small {
  font-size: 0.58rem;
  font-weight: 700;
  color: var(--muted, #6b6280);
}

.customer-daily-block .mobile-prod-icon {
  width: 1.85rem;
  height: 1.85rem;
  border-radius: 0.4rem;
  object-fit: cover;
}

.customer-daily-block .dm-qty {
  justify-self: center;
}

.customer-daily-block .order-prod-line .line-remove {
  justify-self: end;
  border: 0;
  background: transparent;
  color: #be123c;
  cursor: pointer;
  padding: 0.2rem;
  display: inline-grid;
  place-items: center;
}

.customer-daily-block .order-prod-line .line-remove svg {
  width: 1rem;
  height: 1rem;
}

.customer-daily-block .prod-picker-grid {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.customer-daily-block .add-prod-btn {
  margin-top: 0.35rem;
}

.customer-daily-block .add-bill-empty {
  margin: 0.35rem 0;
  font-size: 0.75rem;
  color: var(--muted, #6b6280);
}

.profile-photo-preview.has-img {
  padding: 0;
  overflow: hidden;
}
.profile-photo-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.th-sort {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  font-weight: inherit;
  letter-spacing: inherit;
  text-transform: inherit;
  cursor: pointer;
  padding: 0;
}

.th-sort-arrows {
  display: inline-flex;
  flex-direction: column;
  line-height: 0.65;
  font-size: 0.55rem;
  opacity: 0.35;
}

.th-sort-up,
.th-sort-down {
  display: block;
}

.th-sort.is-active .th-sort-arrows {
  opacity: 1;
  color: var(--primary, #7c6cf0);
}

.th-sort.is-asc .th-sort-up,
.th-sort.is-desc .th-sort-down {
  opacity: 1;
}

.th-sort.is-asc .th-sort-down,
.th-sort.is-desc .th-sort-up {
  opacity: 0.3;
}

.cust-area-cell {
  max-width: 14rem;
}

.cust-area-text {
  display: block;
  max-width: 14rem;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.customers-pager {
  margin-top: 0.55rem;
  padding: 0.55rem 0.7rem;
  border-radius: 1rem;
  border: 1px solid rgba(255, 255, 255, 0.58);
  background:
    linear-gradient(180deg, rgba(255, 255, 255, 0.94), rgba(255, 255, 255, 0.88));
  box-shadow: var(--shadow-control, 0 1px 2px rgba(76, 58, 160, 0.06));
  gap: 0.75rem;
}

.customers-pager-count {
  font-size: 0.875rem;
  font-weight: 600;
  letter-spacing: -0.01em;
  color: var(--muted, #6b6280);
}

.customers-pager-controls {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.45rem;
  margin: 0;
  padding: 0;
  background: none;
  border: 0;
  box-shadow: none;
}

.customers-pager-size {
  display: inline-flex;
  align-items: center;
  gap: 0.4rem;
  margin: 0;
  height: var(--control-h, 2.6rem);
  color: var(--muted, #6b6280);
  font-size: 0.78rem;
  font-weight: 600;
  letter-spacing: -0.01em;
}

.customers-pager-size select {
  box-sizing: border-box;
  height: var(--control-h, 2.6rem);
  min-height: var(--control-h, 2.6rem);
  max-height: var(--control-h, 2.6rem);
  min-width: 4.25rem;
  padding: 0 1.85rem 0 0.85rem;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.62);
  background:
    linear-gradient(180deg, rgba(255, 255, 255, 0.78), rgba(237, 231, 255, 0.42));
  background-image:
    linear-gradient(180deg, rgba(255, 255, 255, 0.78), rgba(237, 231, 255, 0.42)),
    url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='12' height='8' viewBox='0 0 12 8'%3E%3Cpath fill='%237c6cf0' d='M1.2 1.4 6 6.2l4.8-4.8'/%3E%3C/svg%3E");
  background-repeat: no-repeat, no-repeat;
  background-position: 0 0, right 0.7rem center;
  background-size: auto, 0.65rem;
  box-shadow: var(--shadow-control, 0 1px 2px rgba(76, 58, 160, 0.06));
  -webkit-backdrop-filter: blur(12px) saturate(1.5);
  backdrop-filter: blur(12px) saturate(1.5);
  font: inherit;
  font-size: 0.875rem;
  font-weight: 600;
  letter-spacing: -0.015em;
  color: var(--primary, #7c6cf0);
  cursor: pointer;
  appearance: none;
  -webkit-appearance: none;
}

.customers-pager-controls .btn {
  margin: 0;
}

</style>
