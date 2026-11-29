<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '@/api/http'
import { useTripStore } from '@/stores/trip'
import { apiErrorMessage } from '@/utils/apiError'
import { productIcon } from '@/utils/productIcon'

const router = useRouter()
const trip = useTripStore()
const { t, showGlassToast } = inject('fieldUi')

const products = ref([])
const selected = reactive({})
const notes = ref('')
const error = ref('')
const saving = ref(false)
const showPicker = ref(false)
const draftIds = reactive({})

const selectedLines = computed(() => Object.values(selected))
const draftCount = computed(() => Object.keys(draftIds).filter((id) => draftIds[id]).length)

onMounted(async () => {
  const { data } = await http.get('/products', { params: { activeOnly: true } })
  products.value = (data || []).filter((p) => p.status !== 'INACTIVE')
})

function openPicker() {
  Object.keys(draftIds).forEach((k) => delete draftIds[k])
  Object.keys(selected).forEach((id) => {
    draftIds[id] = true
  })
  showPicker.value = true
}

function closePicker() {
  showPicker.value = false
}

function toggleDraft(p) {
  if (draftIds[p.id]) delete draftIds[p.id]
  else draftIds[p.id] = true
}

function confirmPicker() {
  const keep = new Set(
    Object.keys(draftIds)
      .filter((id) => draftIds[id])
      .map(String),
  )
  Object.keys(selected).forEach((id) => {
    if (!keep.has(String(id))) delete selected[id]
  })
  products.value.forEach((p) => {
    if (!keep.has(String(p.id))) return
    if (selected[p.id]) return
    selected[p.id] = {
      productId: p.id,
      name: p.name,
      imagePath: p.imagePath,
      qty: 1,
    }
  })
  showPicker.value = false
}

function removeLine(id) {
  delete selected[id]
}

function adjust(id, d) {
  if (!selected[id]) return
  selected[id].qty = Math.max(0, (selected[id].qty || 0) + d)
}

async function confirmLoad() {
  error.value = ''
  const lines = selectedLines.value.filter((l) => l.qty > 0)
  if (!lines.length) {
    error.value = 'Add at least one product qty'
    return
  }
  saving.value = true
  try {
    await trip.confirmLoad(lines, notes.value)
    showGlassToast(t('startTrip'), t('tripOnRoute'))
    router.push({ name: 'helper-home' })
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not start trip')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="screen active">
    <button type="button" class="back-link" @click="router.push({ name: 'helper-home' })">← {{ t('home') }}</button>
    <h2 class="screen-title">{{ t('plantOutTitle') }}</h2>
    <p class="muted" style="margin: -0.35rem 0 0.65rem">{{ t('plantOutHint') }}</p>
    <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>

    <div class="list-card" style="padding: 0.75rem">
      <label style="margin: 0">{{ t('loadProducts') }}</label>

      <div v-for="line in selectedLines" :key="line.productId" class="dm-row field-prod-line">
        <div class="dm-prod">
          <span class="dm-prod-media">
            <img class="mobile-prod-icon" :src="productIcon(line)" alt="" />
          </span>
          <span class="dm-prod-name"><strong>{{ line.name }}</strong></span>
        </div>
        <div class="stepper">
          <button type="button" @click="adjust(line.productId, -1)">−</button>
          <strong class="stepper-val">{{ line.qty }}</strong>
          <button type="button" @click="adjust(line.productId, 1)">+</button>
        </div>
        <button
          type="button"
          class="line-remove"
          title="Remove"
          :aria-label="`Remove ${line.name}`"
          @click="removeLine(line.productId)"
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

      <p v-if="!selectedLines.length" class="muted" style="text-align: center; padding: 0.75rem 0 0.25rem">
        No products yet
      </p>
      <button type="button" class="btn btn-ghost btn-sm add-prod-btn" @click="openPicker">
        + Add Products
      </button>
    </div>

    <div class="form-field" style="margin-top: 0.75rem">
      <label>{{ t('plantWitness') }}</label>
      <input v-model="notes" type="text" placeholder="Optional" />
    </div>

    <div class="sticky-cta">
      <button type="button" class="full-btn" :disabled="saving" @click="confirmLoad">
        {{ saving ? '…' : t('startTrip') }}
      </button>
    </div>
    <p class="muted" style="text-align: center; font-size: 0.72rem; margin: 0.45rem 0 0">{{ t('loadRule') }}</p>

    <div v-if="showPicker" class="field-picker-sheet" @click.self="closePicker">
      <div class="field-picker-panel" role="dialog" aria-modal="true" :aria-label="t('selectProducts')">
        <div class="bottom-sheet-handle" />
        <div class="prod-picker-head">
          <p class="prod-picker-label">{{ t('selectProducts') }}</p>
          <span class="prod-picker-count">{{ draftCount }} selected</span>
        </div>
        <div class="field-picker-grid">
          <button
            v-for="p in products"
            :key="p.id"
            type="button"
            class="field-pick"
            :class="{ 'is-selected': !!draftIds[p.id] }"
            @click="toggleDraft(p)"
          >
            <img :src="productIcon(p)" alt="" />
            <strong>{{ p.name }}</strong>
          </button>
        </div>
        <div class="prod-picker-actions">
          <button type="button" class="btn btn-ghost btn-sm" @click="closePicker">{{ t('cancel') }}</button>
          <button type="button" class="btn btn-primary btn-sm" @click="confirmPicker">Confirm</button>
        </div>
      </div>
    </div>
  </div>
</template>
