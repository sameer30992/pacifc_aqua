<script setup>
import { computed, ref, watch } from 'vue'
import IosDateTimeField from '@/components/IosDateTimeField.vue'
import IosSelectField from '@/components/IosSelectField.vue'
import PersonAvatar from '@/components/PersonAvatar.vue'
import { productAllowsEmpty } from '@/utils/productEmpty'

const props = defineProps({
  open: { type: Boolean, default: false },
  title: { type: String, default: 'Add visit' },
  titleId: { type: String, default: 'visitEntryTitle' },
  submitLabel: { type: String, default: 'Save' },
  products: { type: Array, default: () => [] },
  customer: { type: Object, default: null },
  helper: { type: Object, default: null },
  metaLine: { type: String, default: '' },
  productsLabel: { type: String, default: '' },
  hint: { type: String, default: '' },
  error: { type: String, default: '' },
  /** When true, hide the products header / bill total / hint strip. */
  compactProducts: { type: Boolean, default: false },
})

const lines = defineModel('lines', { type: Array, default: () => [] })
const amountPaid = defineModel('amountPaid', { type: Number, default: 0 })
const paymentMode = defineModel('paymentMode', { type: String, default: 'CASH' })
const remarks = defineModel('remarks', { type: String, default: '' })
/** ISO instant for visit / payment date-time */
const visitAt = defineModel('visitAt', { type: String, default: '' })

const emit = defineEmits(['close', 'submit'])

function nowIso() {
  return new Date().toISOString()
}

const payModeOptions = [
  { value: 'CASH', label: 'Cash', ico: '₹' },
  { value: 'UPI', label: 'UPI', ico: '⌁' },
  { value: 'BANK', label: 'Bank', ico: '⌂' },
  { value: 'CREDIT', label: 'Credit', ico: '◷' },
]

const showPicker = ref(false)
const pickSelected = ref(new Set())
let lineUid = 0

const catalogProducts = computed(() => {
  const raw = props.products
  return Array.isArray(raw) ? raw : []
})

const billTotal = computed(() =>
  (lines.value || []).reduce((sum, line) => {
    const p = productById(line.productId)
    return sum + (p ? Number(p.defaultRate || 0) * Number(line.qtyDiya || 0) : 0)
  }, 0),
)

const priorDue = computed(() => Number(props.customer?.due || 0))

/** Amount above this bill + outstanding prior due becomes advance credit. */
const advanceCredit = computed(() => {
  const owed = Math.max(0, billTotal.value) + Math.max(0, priorDue.value)
  const paid = Number(amountPaid.value) || 0
  return Math.max(0, paid - owed)
})

function stockOf(p) {
  return Math.max(0, Number(p?.stock) || 0)
}

/** Jars with 0 stock can still be added for empty returns only. */
function canPickProduct(p) {
  if (!p) return false
  if ((lines.value || []).some((l) => Number(l.productId) === Number(p.id))) return false
  if (stockOf(p) > 0) return true
  return productAllowsEmpty(p)
}

function pickerStockLabel(p) {
  const left = stockOf(p)
  if (left > 0) return `${left} in stock`
  if (productAllowsEmpty(p)) return '0 stock · empty OK'
  return 'Out of stock'
}

const availableProducts = computed(() =>
  catalogProducts.value.filter((p) => canPickProduct(p)),
)

const pickableCatalog = computed(() =>
  catalogProducts.value.filter(
    (p) =>
      canPickProduct(p) || (lines.value || []).some((l) => Number(l.productId) === Number(p.id)),
  ),
)

const showProductsHeader = computed(
  () =>
    !props.compactProducts &&
    !!(props.productsLabel || props.hint),
)

const addProductLabel = computed(() =>
  (lines.value || []).length ? '＋ Add another product' : '＋ Add product',
)

function inr(n) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(n || 0)
}

function productById(id) {
  return catalogProducts.value.find((p) => p.id === id)
}

function productIcon(p) {
  if (!p?.imagePath) return '/assets/products/icon-jar-20l.png'
  return p.imagePath.startsWith('/') ? p.imagePath : `/${p.imagePath}`
}

function allowsEmpty(line) {
  return productAllowsEmpty(productById(line.productId))
}

function maxGivenFor(line) {
  return stockOf(productById(line.productId))
}

function stepQty(line, field, delta) {
  if (field === 'qtyMila' && !allowsEmpty(line)) {
    line.qtyMila = 0
    return
  }
  const next = Math.max(0, (Number(line[field]) || 0) + delta)
  if (field === 'qtyDiya') {
    line.qtyDiya = Math.min(next, maxGivenFor(line))
    return
  }
  line[field] = next
}

function removeLine(uid) {
  lines.value = (lines.value || []).filter((l) => l.uid !== uid)
}

function selectPayMode(mode) {
  paymentMode.value = mode
  if (mode === 'CREDIT') amountPaid.value = 0
}

function onPaidInput(ev) {
  const raw = ev?.target?.value
  if (raw === '' || raw == null) {
    amountPaid.value = 0
    return
  }
  amountPaid.value = Math.max(0, Number(raw) || 0)
}

const paidDisplay = computed(() =>
  amountPaid.value > 0 ? amountPaid.value : '',
)

function openPicker() {
  if (!catalogProducts.value.length) return
  showPicker.value = true
  pickSelected.value = new Set()
}

/** Tap a product to add it immediately (avoids hidden “Add selected” below the fold). */
function togglePick(id) {
  const p = productById(id)
  if (!canPickProduct(p)) return
  const left = stockOf(p)
  const emptyOk = productAllowsEmpty(p)
  lines.value = [
    ...(lines.value || []),
    {
      uid: `ve${++lineUid}`,
      productId: id,
      qtyDiya: left > 0 ? 1 : 0,
      qtyMila: left > 0 ? 0 : emptyOk ? 1 : 0,
    },
  ]
  // Non-jar products never carry empty qty
  const added = lines.value[lines.value.length - 1]
  if (!emptyOk) added.qtyMila = 0
  pickSelected.value = new Set(pickSelected.value).add(id)
  if (!availableProducts.value.length) {
    showPicker.value = false
    pickSelected.value = new Set()
  }
}

function cancelPick() {
  pickSelected.value = new Set()
  showPicker.value = false
}

function confirmPick() {
  pickSelected.value = new Set()
  showPicker.value = false
}

function close() {
  showPicker.value = false
  pickSelected.value = new Set()
  emit('close')
}

watch(
  () => props.open,
  (open) => {
    if (!open) {
      showPicker.value = false
      pickSelected.value = new Set()
      return
    }
    if (!visitAt.value) visitAt.value = nowIso()
    // Keep product list closed until "＋ Add product" is clicked
    showPicker.value = false
    pickSelected.value = new Set()
  },
)
</script>

<template>
  <Teleport to="body">
    <div v-if="open" class="bill-modal add-bill-modal">
      <div class="bill-modal-backdrop" @click="close" />
      <div
        class="bill-modal-panel add-bill-panel"
        role="dialog"
        aria-modal="true"
        :aria-labelledby="titleId"
      >
        <div class="visit-dense add-bill-body">
          <div class="visit-top">
            <button type="button" class="back-link" @click="close">←</button>
            <h2 :id="titleId" class="screen-title">{{ title }}</h2>
            <button type="button" class="modal-close-btn" aria-label="Close" @click="close">×</button>
          </div>

          <div v-if="customer" class="deliver-parties">
            <div class="deliver-party deliver-party-customer">
              <PersonAvatar
                type="customer"
                :name="customer.name"
                :photo="customer.avatarPath"
                :phone="customer.phone"
                :address="customer.area"
                :card-no="customer.cardNo"
                :balance="customer.due"
                size="md"
              />
              <div class="deliver-party-text">
                <strong>{{ customer.name || '—' }}</strong>
                <small>
                  Due <b class="warn">{{ inr(customer.due) }}</b>
                  <span v-if="customer.area"> · {{ customer.area }}</span>
                </small>
                <small v-if="metaLine" class="muted">{{ metaLine }}</small>
              </div>
            </div>
            <div v-if="helper" class="deliver-party deliver-party-helper">
              <div class="deliver-party-text deliver-party-text-end">
                <span class="deliver-party-label">Helper</span>
                <strong>{{ helper.name || '—' }}</strong>
              </div>
              <PersonAvatar
                type="employee"
                kind="user"
                :name="helper.name"
                :photo="helper.avatarPath"
                :phone="helper.phone"
                :email="helper.email"
                :role="helper.role"
                size="md"
              />
            </div>
          </div>

          <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>

          <div class="field field-tight add-bill-products">
            <div v-if="showProductsHeader" class="dm-head">
              <label v-if="productsLabel" style="margin:0">{{ productsLabel }}</label>
              <span v-if="productsLabel" class="dm-bill">Bill <span>{{ inr(billTotal) }}</span></span>
            </div>
            <p v-if="!compactProducts && hint" class="deliver-hint muted">{{ hint }}</p>

            <div v-if="lines.length" class="dm-cols">
              <span class="dm-col-label dm-col-prod"><strong>Product</strong></span>
              <span class="dm-col-label"><strong>Given</strong><small>दिया</small></span>
              <span class="dm-col-label"><strong>Empty</strong><small>मिला</small></span>
              <span class="dm-col-del" aria-hidden="true" />
            </div>

            <div
              v-for="line in lines"
              :key="line.uid"
              class="dm-row add-bill-line"
            >
              <div class="dm-prod">
                <span class="dm-prod-media">
                  <img
                    class="mobile-prod-icon"
                    :src="productIcon(productById(line.productId))"
                    alt=""
                  />
                </span>
                <span class="dm-prod-name">
                  {{ productById(line.productId)?.name || '—' }}
                  <small>₹{{ productById(line.productId)?.defaultRate ?? 0 }}</small>
                </span>
              </div>
              <div class="dm-qty">
                <div class="stepper">
                  <button type="button" @click="stepQty(line, 'qtyDiya', -1)">−</button>
                  <strong
                    class="stepper-val"
                    :aria-label="`${productById(line.productId)?.name || 'Product'} given`"
                  >{{ line.qtyDiya }}</strong>
                  <button type="button" @click="stepQty(line, 'qtyDiya', 1)">+</button>
                </div>
              </div>
              <div class="dm-qty">
                <div v-if="allowsEmpty(line)" class="stepper">
                  <button type="button" @click="stepQty(line, 'qtyMila', -1)">−</button>
                  <strong
                    class="stepper-val"
                    :aria-label="`${productById(line.productId)?.name || 'Product'} empty`"
                  >{{ line.qtyMila }}</strong>
                  <button type="button" @click="stepQty(line, 'qtyMila', 1)">+</button>
                </div>
                <span v-else class="dm-empty-na" title="Empty return only for jars">—</span>
              </div>
              <button
                type="button"
                class="line-remove"
                title="Remove product"
                :aria-label="`Remove ${productById(line.productId)?.name || 'product'}`"
                @click="removeLine(line.uid)"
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

            <p v-if="!lines.length && !catalogProducts.length" class="add-bill-empty">
              No products in catalog
            </p>
            <p v-else-if="!lines.length && !availableProducts.length" class="add-bill-empty">
              No products in stock to add
            </p>

            <button
              v-if="availableProducts.length && !showPicker"
              type="button"
              class="btn btn-ghost btn-sm add-prod-btn"
              @click="openPicker"
            >
              {{ addProductLabel }}
            </button>

            <div v-if="showPicker && pickableCatalog.length" class="prod-picker">
              <div class="prod-picker-head">
                <p class="prod-picker-label">Tap to add products</p>
                <span class="prod-picker-count">{{ lines.length }} on bill</span>
              </div>
              <div class="prod-picker-grid">
                <button
                  v-for="p in pickableCatalog"
                  :key="p.id"
                  type="button"
                  class="prod-pick"
                  :class="{
                    'is-selected': pickSelected.has(p.id),
                    'is-used': lines.some((l) => l.productId === p.id),
                    'is-oos': stockOf(p) <= 0,
                  }"
                  :disabled="!canPickProduct(p)"
                  @click="togglePick(p.id)"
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
                  <small class="prod-pick-stock">{{ pickerStockLabel(p) }}</small>
                </button>
              </div>
              <div class="prod-picker-actions">
                <button type="button" class="btn btn-ghost btn-sm" @click="cancelPick">Cancel</button>
                <button type="button" class="btn btn-primary btn-sm" @click="confirmPick">
                  {{ pickSelected.size ? 'Done' : 'Close' }}
                </button>
              </div>
            </div>
          </div>

          <div class="deliver-pay">
            <div class="deliver-pay-head">
              <div>
                <span class="deliver-pay-kicker">This bill</span>
                <strong class="deliver-pay-total">{{ inr(billTotal) }}</strong>
              </div>
              <div class="deliver-pay-due">
                <span class="deliver-pay-kicker">{{ priorDue < 0 ? 'Prior advance' : 'Prior due' }}</span>
                <strong :class="priorDue < 0 ? 'bill-amt-credit' : 'warn'">{{ inr(priorDue) }}</strong>
              </div>
            </div>

            <div class="deliver-tender-row">
              <div class="deliver-tender deliver-tender-amount">
                <label :for="`${titleId}-collected`">Amount collected</label>
                <div class="deliver-tender-input">
                  <span aria-hidden="true">₹</span>
                  <input
                    :id="`${titleId}-collected`"
                    :value="paidDisplay"
                    type="number"
                    min="0"
                    inputmode="numeric"
                    placeholder="0"
                    @input="onPaidInput"
                  />
                </div>
              </div>
              <div class="deliver-tender deliver-tender-mode">
                <span class="deliver-tender-label">Payment mode</span>
                <IosSelectField
                  :model-value="paymentMode"
                  class="deliver-pay-select"
                  :options="payModeOptions"
                  aria-label="Payment method"
                  placeholder="Mode"
                  @update:model-value="selectPayMode"
                />
              </div>
            </div>
            <p v-if="advanceCredit > 0" class="deliver-advance-hint">
              Advance {{ inr(advanceCredit) }} will stay on account
            </p>

            <div class="deliver-tender deliver-visit-at">
              <label :for="`${titleId}-visit-at`">Date of payment</label>
              <IosDateTimeField
                :id="`${titleId}-visit-at`"
                v-model="visitAt"
                class="deliver-datetime-field"
                aria-label="Date of payment"
                placeholder="Select date & time"
              />
            </div>
          </div>

          <div class="field field-tight">
            <label>Remarks</label>
            <input
              v-model="remarks"
              type="text"
              placeholder="Optional note · extras, gate code…"
            />
          </div>

          <div class="visit-save-bar form-actions">
            <button type="button" class="btn btn-ghost" @click="close">Cancel</button>
            <button type="button" class="btn btn-primary" @click="emit('submit')">
              {{ submitLabel }}
            </button>
          </div>
        </div>
      </div>
    </div>
  </Teleport>
</template>
