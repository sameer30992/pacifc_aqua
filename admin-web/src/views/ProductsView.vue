<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import http from '@/api/http'
import AppConfirmDialog from '@/components/AppConfirmDialog.vue'
import IosSelectField from '@/components/IosSelectField.vue'
import TablePager from '@/components/TablePager.vue'
import { apiErrorMessage } from '@/utils/apiError'
import { MAX_IMAGE_LABEL, readImageAsDataUrl } from '@/utils/imageUpload'

const UNIT_OPTIONS = [
  { value: 'jar', label: 'Jar', sub: 'Returnable · empties allowed' },
  { value: 'bottle', label: 'Bottle', sub: 'Sold by box' },
  { value: 'pouch', label: 'Pouch', sub: 'Sold by box' },
  { value: 'pcs', label: 'Pcs', sub: 'Accessory / other' },
]

const rows = ref([])
const showForm = ref(false)
const error = ref('')
const openMenuId = ref(null)
const menuPos = ref({ top: 0, left: 0 })
const draftStock = reactive({})
const savingStockId = ref(null)
const photoFile = ref(null)
const page = ref(0)
const pageSize = ref(25)
const pageSizeOptions = [10, 25, 50, 100]

const form = reactive({
  id: null,
  code: '',
  name: '',
  unit: 'jar',
  defaultRate: 40,
  costRate: 0,
  caseQty: null,
  stock: 0,
  status: 'ACTIVE',
  imagePath: '/assets/products/icon-jar-20l.png',
})

/** Bottle / pouch products are sold by the box. */
function usesCasePack(unit) {
  const u = String(unit || '').trim().toLowerCase()
  return u === 'bottle' || u === 'pouch'
}

function caseQtyOf(p) {
  const n = Number(p?.caseQty)
  return Number.isFinite(n) && n > 1 ? n : null
}

function unitRateOf(p) {
  if (p?.unitRate != null) return Number(p.unitRate)
  const qty = caseQtyOf(p)
  const rate = Number(p?.defaultRate)
  if (!qty || !Number.isFinite(rate)) return null
  return Math.round((rate / qty) * 100) / 100
}

const formUnitRate = computed(() => {
  if (!usesCasePack(form.unit)) return null
  const qty = Number(form.caseQty)
  const rate = Number(form.defaultRate)
  if (!Number.isFinite(qty) || qty <= 1 || !Number.isFinite(rate)) return null
  return Math.round((rate / qty) * 100) / 100
})

const unitOptions = computed(() => {
  const list = [...UNIT_OPTIONS]
  const current = String(form.unit || '').trim().toLowerCase()
  if (current && !list.some((o) => o.value === current)) {
    list.unshift({ value: current, label: current })
  }
  return list
})

function onUnitChange(v) {
  form.unit = String(v || 'jar').trim().toLowerCase() || 'jar'
  if (!usesCasePack(form.unit)) form.caseQty = null
}

function unitLabel(unit) {
  const u = String(unit || '').trim().toLowerCase()
  return UNIT_OPTIONS.find((o) => o.value === u)?.label || unit || '—'
}

const confirmState = reactive({
  open: false,
  title: 'Remove product',
  message: '',
  product: null,
})

const stockPay = reactive({
  open: false,
  product: null,
  stock: 0,
  delta: 0,
  message: '',
  amountPaid: 0,
})

const openMenuProduct = computed(() => {
  if (openMenuId.value == null) return null
  return rows.value.find((p) => p.id === openMenuId.value) || null
})

const totalPages = computed(() =>
  Math.max(1, Math.ceil(rows.value.length / pageSize.value) || 1),
)

const pagedRows = computed(() => {
  const start = page.value * pageSize.value
  return rows.value.slice(start, start + pageSize.value)
})

const pagerLabel = computed(() => {
  const n = rows.value.length
  if (!n) return 'No products yet'
  const start = page.value * pageSize.value + 1
  const end = Math.min((page.value + 1) * pageSize.value, n)
  return `Showing ${start}–${end} of ${n}`
})

function prevPage() {
  if (page.value <= 0) return
  page.value -= 1
}

function nextPage() {
  if (page.value + 1 >= totalPages.value) return
  page.value += 1
}

function onPageSizeChange(n) {
  pageSize.value = Number(n) || pageSize.value
  page.value = 0
}

function inr(n) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(n || 0)
}

function imgSrc(p) {
  const path = typeof p === 'string' ? p : p?.imagePath
  if (!path) return '/assets/products/icon-jar-20l.png'
  return path.startsWith('/') ? path : `/${path}`
}

function stockDraft(p) {
  return draftStock[p.id] != null ? draftStock[p.id] : p.stock
}

function stockPending(p) {
  return draftStock[p.id] != null && Number(draftStock[p.id]) !== Number(p.stock)
}

async function load() {
  error.value = ''
  try {
    const { data } = await http.get('/products')
    rows.value = data || []
    for (const p of rows.value) {
      if (draftStock[p.id] != null && !stockPending(p)) delete draftStock[p.id]
    }
  } catch (e) {
    error.value = apiErrorMessage(e, 'Failed to load products')
  }
}

function openCreate() {
  closeMenu()
  Object.assign(form, {
    id: null,
    code: '',
    name: '',
    unit: 'jar',
    defaultRate: 40,
    costRate: 0,
    caseQty: null,
    stock: 0,
    status: 'ACTIVE',
    imagePath: '',
  })
  if (photoFile.value) photoFile.value.value = ''
  error.value = ''
  showForm.value = true
}

function openEdit(p) {
  closeMenu()
  Object.assign(form, {
    id: p.id,
    code: p.code || '',
    name: p.name,
    unit: p.unit || 'jar',
    defaultRate: Number(p.defaultRate) || 0,
    costRate: Number(p.costRate) || 0,
    caseQty: caseQtyOf(p),
    stock: Number(p.stock) || 0,
    status: p.status || 'ACTIVE',
    imagePath: p.imagePath || '',
  })
  if (photoFile.value) photoFile.value.value = ''
  error.value = ''
  showForm.value = true
}

async function onPhotoFile(ev) {
  const input = ev.target
  const file = input?.files?.[0]
  if (!file) return
  error.value = ''
  try {
    form.imagePath = await readImageAsDataUrl(file)
  } catch (err) {
    error.value = err?.message || `Image must be under ${MAX_IMAGE_LABEL}`
    form.imagePath = ''
  } finally {
    if (input) input.value = ''
  }
}

function clearPhoto() {
  form.imagePath = ''
  if (photoFile.value) photoFile.value.value = ''
}

async function save() {
  error.value = ''
  if (!form.name.trim()) {
    error.value = 'Enter product name'
    return
  }
  if (form.defaultRate == null || Number(form.defaultRate) < 0) {
    error.value = 'Enter a valid rate'
    return
  }
  try {
    const unit = form.unit.trim() || 'jar'
    const caseQtyRaw = Number(form.caseQty)
    const caseQty =
      usesCasePack(unit) && Number.isFinite(caseQtyRaw) && caseQtyRaw > 1
        ? Math.floor(caseQtyRaw)
        : null
    if (usesCasePack(unit) && !caseQty) {
      error.value = 'Enter bottles / pouches per box (e.g. 12, 24)'
      return
    }
    if (form.costRate == null || Number(form.costRate) < 0) {
      error.value = 'Enter a valid buy price'
      return
    }
    const payload = {
      code: form.code || undefined,
      name: form.name.trim(),
      unit,
      defaultRate: Number(form.defaultRate) || 0,
      costRate: Number(form.costRate) || 0,
      caseQty,
      stock: Math.max(0, Number(form.stock) || 0),
      status: form.status,
    }
    // Only send image when newly uploaded (data URL), cleared, or creating.
    // Omitting on edit keeps the existing path and avoids re-validating seed assets.
    const img = form.imagePath || ''
    if (!form.id || img.startsWith('data:') || img === '') {
      payload.imagePath = img || null
    }
    if (form.id) await http.put(`/products/${form.id}`, payload)
    else await http.post('/products', payload)
    showForm.value = false
    await load()
  } catch (e) {
    error.value = apiErrorMessage(e, 'Save failed')
  }
}

function bumpDraft(p, delta) {
  const next = Math.max(0, Number(stockDraft(p)) + delta)
  draftStock[p.id] = next
}

function onDraftInput(p, ev) {
  const n = Math.max(0, Math.floor(Number(ev.target.value) || 0))
  draftStock[p.id] = n
}

async function patchStock(p, stock, amountPaid) {
  if (savingStockId.value === p.id) return
  savingStockId.value = p.id
  error.value = ''
  try {
    const body = { stock }
    if (amountPaid != null) body.amountPaid = amountPaid
    await http.patch(`/products/${p.id}/stock`, body)
    delete draftStock[p.id]
    await load()
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not update stock')
  } finally {
    savingStockId.value = null
  }
}

function submitStock(p) {
  if (!stockPending(p) || savingStockId.value === p.id) return
  error.value = ''
  const stock = Math.max(0, Number(draftStock[p.id]) || 0)
  const prev = Math.max(0, Number(p.stock) || 0)
  const delta = stock - prev
  if (delta > 0) {
    const unitCost = Math.max(0, Number(p.costRate) || 0)
    const unitWord = usesCasePack(p.unit) ? 'boxes' : 'units'
    stockPay.product = p
    stockPay.stock = stock
    stockPay.delta = delta
    stockPay.amountPaid = Math.round(delta * unitCost)
    stockPay.message = `Stock +${delta} ${unitWord} of ${p.name}.\nEnter what you paid for this stock-in.`
    stockPay.open = true
    return
  }
  patchStock(p, stock, null)
}

function cancelStockPay() {
  stockPay.open = false
  stockPay.product = null
}

function confirmStockPay() {
  const p = stockPay.product
  if (!p) {
    cancelStockPay()
    return
  }
  const stock = stockPay.stock
  const paid = Math.max(0, Math.floor(Number(stockPay.amountPaid) || 0))
  cancelStockPay()
  patchStock(p, stock, paid)
}

function askRemove(p) {
  closeMenu()
  confirmState.product = p
  confirmState.title = 'Remove product'
  confirmState.message = `Deactivate “${p.name}”? It will be hidden from new bills.`
  confirmState.open = true
}

async function confirmRemove() {
  const p = confirmState.product
  confirmState.open = false
  confirmState.product = null
  if (!p) return
  error.value = ''
  try {
    await http.delete(`/products/${p.id}`)
    await load()
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not remove product')
  }
}

function placeMenu(event) {
  const btn = event.currentTarget
  const rect = btn.getBoundingClientRect()
  const panelW = 150
  let left = rect.right - panelW
  left = Math.max(8, Math.min(left, window.innerWidth - panelW - 8))
  menuPos.value = { top: rect.bottom + 6, left }
}

function toggleMenu(p, event) {
  if (openMenuId.value === p.id) {
    openMenuId.value = null
    return
  }
  placeMenu(event)
  openMenuId.value = p.id
}

function closeMenu() {
  openMenuId.value = null
}

function onDocClick(ev) {
  if (!openMenuId.value) return
  if (ev.target?.closest?.('.order-menu, .order-menu-panel')) return
  closeMenu()
}

onMounted(() => {
  load()
  document.addEventListener('click', onDocClick)
})
onBeforeUnmount(() => {
  document.removeEventListener('click', onDocClick)
})
</script>

<template>
  <div class="screen active has-table-pager">
    <div class="ledger-head">
      <div>
        <h2>Products</h2>
        <p class="muted">Update stock · edit rates · add or remove</p>
      </div>
      <button type="button" class="btn btn-primary" @click="openCreate">＋ Add product</button>
    </div>

    <p v-if="error && !showForm" class="form-banner-error" role="alert">{{ error }}</p>

    <div v-if="showForm" class="admin-form form-panel new-order-form">
      <div class="form-panel-head">
        <h3>{{ form.id ? 'Edit product' : 'Add product' }}</h3>
      </div>
      <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
      <div class="form-grid two">
        <div class="form-field">
          <label>Name <span class="req">*</span></label>
          <input v-model="form.name" type="text" placeholder="e.g. 20 Ltr Jar" />
        </div>
        <div class="form-field">
          <label>Unit <span class="req">*</span></label>
          <IosSelectField
            :model-value="form.unit"
            :options="unitOptions"
            aria-label="Unit"
            placeholder="Select unit"
            @update:model-value="onUnitChange"
          />
        </div>
        <div class="form-field">
          <label>
            {{ usesCasePack(form.unit) ? 'Box price (₹)' : 'Default rate (₹)' }}
            <span class="req">*</span>
          </label>
          <input v-model.number="form.defaultRate" type="number" min="0" step="1" />
          <p v-if="usesCasePack(form.unit)" class="muted" style="margin:0.35rem 0 0;font-size:0.72rem">
            Full box price (what customers pay)
          </p>
        </div>
        <div v-if="usesCasePack(form.unit)" class="form-field">
          <label>Bottles per box <span class="req">*</span></label>
          <input
            v-model.number="form.caseQty"
            type="number"
            min="2"
            step="1"
            placeholder="e.g. 12 or 24"
          />
          <p class="muted" style="margin:0.35rem 0 0;font-size:0.72rem">
            How many bottles/pouches in one box
          </p>
        </div>
        <div v-if="usesCasePack(form.unit)" class="form-field">
          <label>Per bottle (₹)</label>
          <input
            type="text"
            :value="formUnitRate != null ? formUnitRate : '—'"
            disabled
          />
          <p class="muted" style="margin:0.35rem 0 0;font-size:0.72rem">
            Calculated from box price ÷ bottles per box
          </p>
        </div>
        <div class="form-field">
          <label>Buy price (₹)</label>
          <input v-model.number="form.costRate" type="number" min="0" step="1" />
          <p class="muted" style="margin:0.35rem 0 0;font-size:0.72rem">
            What you pay per {{ usesCasePack(form.unit) ? 'box' : 'unit' }} · used for FIFO margin
          </p>
        </div>
        <div class="form-field">
          <label>{{ usesCasePack(form.unit) ? 'Stock (boxes)' : 'Stock' }}</label>
          <input v-model.number="form.stock" type="number" min="0" step="1" />
        </div>
        <div class="form-field">
          <label>Status</label>
          <select v-model="form.status">
            <option value="ACTIVE">Active</option>
            <option value="DEACTIVATED">Deactivated</option>
          </select>
        </div>
      </div>

      <div class="product-image-field">
        <label>Product image</label>
        <div class="product-image-preview-row">
          <div class="product-image-preview" aria-hidden="true">
            <img v-if="form.imagePath" :src="imgSrc(form.imagePath)" alt="" />
          </div>
          <div class="product-image-actions">
            <input ref="photoFile" type="file" accept="image/*" hidden @change="onPhotoFile" />
            <button type="button" class="btn btn-ghost btn-sm" @click="photoFile?.click()">
              Choose image
            </button>
            <button
              v-if="form.imagePath"
              type="button"
              class="btn btn-ghost btn-sm"
              @click="clearPhoto"
            >
              Remove
            </button>
          </div>
        </div>
        <p class="muted product-image-hint">Optional · max {{ MAX_IMAGE_LABEL }}</p>
      </div>

      <div class="form-actions">
        <button type="button" class="btn btn-ghost" @click="showForm = false">Cancel</button>
        <button type="button" class="btn btn-primary" @click="save">Save product</button>
      </div>
    </div>

    <div class="product-grid table-wrap" style="overflow:auto;border:0;background:transparent;box-shadow:none">
      <article
        v-for="p in pagedRows"
        :key="p.id"
        class="product-card"
        :class="{
          'is-inactive': p.status !== 'ACTIVE',
          'has-stock-pending': stockPending(p),
        }"
      >
        <div class="product-card-top">
          <div class="icon-hero">
            <img :src="imgSrc(p)" :alt="p.name" />
          </div>
          <div class="product-card-menu order-menu" @click.stop>
            <button
              type="button"
              class="order-menu-btn"
              :aria-expanded="openMenuId === p.id ? 'true' : 'false'"
              aria-label="Product actions"
              @click="toggleMenu(p, $event)"
            >
              <span class="order-menu-dots" aria-hidden="true" />
            </button>
          </div>
        </div>

        <h3>{{ p.name }}</h3>
        <p>{{ unitLabel(p.unit) }}</p>
        <div class="rate">
          {{ inr(p.defaultRate) }}
          <small v-if="caseQtyOf(p)"> / box</small>
        </div>
        <p v-if="caseQtyOf(p)" class="product-pack-meta muted">
          Box of {{ caseQtyOf(p) }}
          <template v-if="unitRateOf(p) != null">
            · {{ inr(unitRateOf(p)) }}/bottle
          </template>
        </p>
        <p class="product-pack-meta muted">
          Buy {{ inr(p.costRate) }}{{ caseQtyOf(p) ? ' / box' : '' }}
        </p>

        <div class="product-stock-row">
          <span>{{ caseQtyOf(p) ? 'Stock (boxes)' : 'Stock' }}</span>
          <div class="product-stock-stepper">
            <button type="button" aria-label="Decrease stock" @click="bumpDraft(p, -1)">−</button>
            <input
              class="product-stock-input"
              type="number"
              min="0"
              :value="stockDraft(p)"
              :aria-label="`${p.name} stock`"
              @input="onDraftInput(p, $event)"
            />
            <button type="button" aria-label="Increase stock" @click="bumpDraft(p, 1)">+</button>
          </div>
        </div>

        <button
          v-if="stockPending(p)"
          type="button"
          class="btn btn-primary btn-sm product-stock-submit"
          :disabled="savingStockId === p.id"
          @click="submitStock(p)"
        >
          {{ savingStockId === p.id ? 'Saving…' : 'Submit' }}
        </button>
      </article>
    </div>

    <p v-if="!rows.length" class="muted" style="margin-top: 0.75rem">No products yet</p>

    <TablePager
      v-if="rows.length"
      :label="pagerLabel"
      :page="page"
      :total-pages="totalPages"
      :page-size="pageSize"
      :page-size-options="pageSizeOptions"
      @prev="prevPage"
      @next="nextPage"
      @change-size="onPageSizeChange"
    />

    <Teleport to="body">
      <div
        v-if="openMenuProduct"
        class="order-menu-panel order-menu-panel-float"
        role="menu"
        :style="{ top: `${menuPos.top}px`, left: `${menuPos.left}px` }"
        @click.stop
      >
        <button type="button" role="menuitem" @click="openEdit(openMenuProduct)">
          <span class="omi omi-edit" aria-hidden="true" />
          Edit
        </button>
        <button type="button" role="menuitem" class="is-danger" @click="askRemove(openMenuProduct)">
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
      cancel-label="Cancel"
      danger
      @confirm="confirmRemove"
      @cancel="confirmState.open = false"
    />

    <AppConfirmDialog
      :open="stockPay.open"
      title="Stock purchase"
      :message="stockPay.message"
      input-label="Amount paid (₹)"
      input-type="number"
      :input-min="0"
      :input-step="1"
      v-model:input-value="stockPay.amountPaid"
      confirm-label="Save stock"
      cancel-label="Cancel"
      @confirm="confirmStockPay"
      @cancel="cancelStockPay"
    />
  </div>
</template>

<style scoped>
.product-stock-input {
  box-sizing: border-box;
  width: 3.4rem;
  height: 1.55rem;
  margin: 0;
  padding: 0 0.25rem;
  border: 1px solid rgba(124, 108, 240, 0.2);
  border-radius: 0.4rem;
  background: rgba(237, 231, 255, 0.55);
  color: var(--ink, #1e1a2e);
  font: inherit;
  font-size: 0.78rem;
  font-weight: 700;
  text-align: center;
  appearance: textfield;
  -moz-appearance: textfield;
}
.product-stock-input::-webkit-outer-spin-button,
.product-stock-input::-webkit-inner-spin-button {
  appearance: none;
  margin: 0;
}
.product-card.has-stock-pending .product-stock-input {
  border-color: rgba(124, 108, 240, 0.45);
  background: rgba(124, 108, 240, 0.12);
  color: var(--deep, #7c6cf0);
}
.product-pack-meta {
  margin: 0.15rem 0 0;
  font-size: 0.72rem;
  font-weight: 650;
  line-height: 1.3;
}
</style>
