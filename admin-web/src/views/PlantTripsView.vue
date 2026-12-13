<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import http from '@/api/http'
import PersonAvatar from '@/components/PersonAvatar.vue'
import { useHelpersStore } from '@/stores/helpers'
import { useProductsStore } from '@/stores/products'

const helpersStore = useHelpersStore()
const productsStore = useProductsStore()
const rows = ref([])
const summary = ref(null)
const products = computed(() => productsStore.list)
const helpers = computed(() => helpersStore.list)
const showForm = ref(false)
const error = ref('')
const form = reactive({
  helperId: null,
  productId: null,
  qtyLifted: 1,
  notes: '',
})

const selectedProduct = computed(() =>
  products.value.find((p) => Number(p.id) === Number(form.productId)),
)
const plantLeft = computed(() => Math.max(0, Number(selectedProduct.value?.stock) || 0))
const loadableProducts = computed(() =>
  (products.value || []).filter((p) => Math.max(0, Number(p.stock) || 0) > 0),
)

function helperPerson(t) {
  const h = helpersStore.byId(t.helperId)
  return {
    name: h?.name || t.helperName || '',
    photo: h?.avatarPath || t.helperAvatarPath || '',
    phone: h?.phone || '',
    email: h?.email || '',
    role: h?.role || '',
  }
}

function onProductChange() {
  const left = plantLeft.value
  if (left <= 0) form.qtyLifted = 0
  else if (!form.qtyLifted || form.qtyLifted > left) form.qtyLifted = Math.min(10, left)
}

async function load() {
  const [s, t] = await Promise.all([
    http.get('/plant-trips/summary'),
    http.get('/plant-trips'),
  ])
  summary.value = s.data
  rows.value = t.data
}

async function loadMasters() {
  await Promise.all([helpersStore.ensureLoaded(), productsStore.ensureLoaded()])
  form.helperId = helpers.value[0]?.id || null
  const firstInStock = loadableProducts.value[0]
  form.productId = firstInStock?.id || products.value[0]?.id || null
  onProductChange()
}

async function save() {
  error.value = ''
  const left = plantLeft.value
  const qty = Number(form.qtyLifted) || 0
  if (!form.productId) {
    error.value = 'Select a product'
    return
  }
  if (qty <= 0) {
    error.value = 'Qty lifted must be at least 1'
    return
  }
  if (qty > left) {
    error.value =
      left <= 0
        ? `${selectedProduct.value?.name || 'Product'} is out of stock at plant`
        : `Only ${left} ${selectedProduct.value?.name || 'units'} in plant stock`
    return
  }
  try {
    await http.post('/plant-trips', {
      helperId: form.helperId,
      notes: form.notes,
      lines: [{ productId: form.productId, qtyLifted: qty }],
    })
    showForm.value = false
    await loadMasters()
    await load()
  } catch (e) {
    error.value = e.response?.data?.message || 'Failed to log lift'
  }
}

onMounted(async () => {
  await loadMasters()
  await load()
})
</script>

<template>
  <div class="screen active">
    <div class="ledger-head">
      <div>
        <h2>Plant trips</h2>
        <p class="muted">Load / return</p>
      </div>
      <button type="button" class="btn btn-primary" @click="showForm = true">＋ Log plant lift</button>
    </div>

    <div v-if="summary" class="kpi-grid">
      <div class="kpi"><span>20 L Jar in plant</span><strong>{{ summary.jarInPlant }}</strong></div>
      <div class="kpi"><span>Lifted today</span><strong>{{ summary.liftedToday }}</strong></div>
      <div class="kpi"><span>Delivered today</span><strong>{{ summary.deliveredToday }}</strong></div>
      <div class="kpi"><span>Empty returned</span><strong>{{ summary.emptyReturned }}</strong></div>
    </div>

    <div v-if="showForm" class="admin-form form-panel">
      <div class="form-panel-head"><h3>Log plant lift</h3></div>
      <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
      <div class="form-grid two">
        <div class="form-field">
          <label>Helper <span class="req">*</span></label>
          <select v-model="form.helperId">
            <option v-for="h in helpers" :key="h.id" :value="h.id">{{ h.name }}</option>
          </select>
        </div>
        <div class="form-field">
          <label>Product <span class="req">*</span></label>
          <select v-model="form.productId" @change="onProductChange">
            <option v-for="p in products" :key="p.id" :value="p.id" :disabled="(Number(p.stock) || 0) <= 0">
              {{ p.name }} — plant {{ Math.max(0, Number(p.stock) || 0) }}
            </option>
          </select>
          <p v-if="plantLeft <= 0" class="muted" style="margin: 0.35rem 0 0; font-size: 0.75rem">
            Out of stock at plant — stock up first
          </p>
        </div>
        <div class="form-field">
          <label>Qty lifted <span class="muted">(max {{ plantLeft }})</span></label>
          <input
            v-model.number="form.qtyLifted"
            type="number"
            min="1"
            :max="plantLeft || 1"
            :disabled="plantLeft <= 0"
          />
        </div>
        <div class="form-field">
          <label>Notes</label>
          <input v-model="form.notes" type="text" />
        </div>
      </div>
      <div class="form-actions">
        <button type="button" class="btn btn-ghost" @click="showForm = false">Cancel</button>
        <button type="button" class="btn btn-primary" @click="save">Save lift</button>
      </div>
    </div>

    <div class="table-wrap">
      <table class="data-table">
        <thead>
          <tr><th>When</th><th>Helper</th><th>Product</th><th>Lifted</th><th>Delivered</th><th>Empties</th></tr>
        </thead>
        <tbody>
          <template v-for="t in rows" :key="t.id">
            <tr v-for="line in t.lines" :key="t.id + '-' + line.productId">
              <td>{{ new Date(t.startedAt).toLocaleString('en-IN') }}</td>
              <td>
                <span class="person-cell">
                  <PersonAvatar
                    type="employee"
                    kind="user"
                    v-bind="helperPerson(t)"
                    :detail-to="{ name: 'employees' }"
                    detail-label="Open employees"
                    size="sm"
                  />
                  <span>{{ t.helperName }}</span>
                </span>
              </td>
              <td>{{ line.productName }}</td>
              <td>{{ line.qtyLifted }}</td>
              <td>{{ line.qtyDelivered }}</td>
              <td>{{ line.qtyEmpties }}</td>
            </tr>
          </template>
          <tr v-if="!rows.length"><td colspan="6">No plant trips yet</td></tr>
        </tbody>
      </table>
    </div>
  </div>
</template>
