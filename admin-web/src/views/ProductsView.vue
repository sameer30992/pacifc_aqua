<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import http from '@/api/http'
import AppConfirmDialog from '@/components/AppConfirmDialog.vue'
import { apiErrorMessage } from '@/utils/apiError'

const rows = ref([])
const showForm = ref(false)
const error = ref('')
const openMenuId = ref(null)
const menuPos = ref({ top: 0, left: 0 })
const draftStock = reactive({})
const savingStockId = ref(null)
const photoFile = ref(null)

const form = reactive({
  id: null,
  code: '',
  name: '',
  category: 'Jar',
  unit: 'jar',
  defaultRate: 40,
  stock: 0,
  status: 'ACTIVE',
  imagePath: '/assets/products/icon-jar-20l.png',
})

const confirmState = reactive({
  open: false,
  title: 'Remove product',
  message: '',
  product: null,
})

const openMenuProduct = computed(() => {
  if (openMenuId.value == null) return null
  return rows.value.find((p) => p.id === openMenuId.value) || null
})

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
    category: 'Jar',
    unit: 'jar',
    defaultRate: 40,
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
    category: p.category || 'Jar',
    unit: p.unit || 'jar',
    defaultRate: Number(p.defaultRate) || 0,
    stock: Number(p.stock) || 0,
    status: p.status || 'ACTIVE',
    imagePath: p.imagePath || '',
  })
  if (photoFile.value) photoFile.value.value = ''
  error.value = ''
  showForm.value = true
}

function onPhotoFile(ev) {
  const file = ev.target.files?.[0]
  if (!file) return
  const reader = new FileReader()
  reader.onload = () => {
    form.imagePath = String(reader.result || '')
  }
  reader.readAsDataURL(file)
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
    const payload = {
      code: form.code || undefined,
      name: form.name.trim(),
      category: form.category.trim() || 'Jar',
      unit: form.unit.trim() || 'jar',
      defaultRate: Number(form.defaultRate) || 0,
      stock: Math.max(0, Number(form.stock) || 0),
      status: form.status,
      imagePath: form.imagePath || null,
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

async function submitStock(p) {
  if (!stockPending(p) || savingStockId.value === p.id) return
  savingStockId.value = p.id
  error.value = ''
  try {
    const stock = Math.max(0, Number(draftStock[p.id]) || 0)
    await http.patch(`/products/${p.id}/stock`, { stock })
    delete draftStock[p.id]
    await load()
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not update stock')
  } finally {
    savingStockId.value = null
  }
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
  <div class="screen active">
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
          <label>Category</label>
          <input v-model="form.category" type="text" placeholder="Jar / Bottle / Accessory" />
        </div>
        <div class="form-field">
          <label>Unit</label>
          <input v-model="form.unit" type="text" placeholder="jar" />
        </div>
        <div class="form-field">
          <label>Default rate (₹) <span class="req">*</span></label>
          <input v-model.number="form.defaultRate" type="number" min="0" step="1" />
        </div>
        <div class="form-field">
          <label>Stock</label>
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
        <p class="muted product-image-hint">Optional · upload a new product photo</p>
      </div>

      <div class="form-actions">
        <button type="button" class="btn btn-ghost" @click="showForm = false">Cancel</button>
        <button type="button" class="btn btn-primary" @click="save">Save product</button>
      </div>
    </div>

    <div class="product-grid">
      <article
        v-for="p in rows"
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
        <p>{{ p.category }} · {{ p.unit }}</p>
        <div class="rate">{{ inr(p.defaultRate) }}</div>

        <div class="product-stock-row">
          <span>Stock</span>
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
</style>
