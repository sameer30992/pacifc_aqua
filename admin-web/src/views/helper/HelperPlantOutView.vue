<script setup>
import { inject, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '@/api/http'
import { useTripStore } from '@/stores/trip'
import { apiErrorMessage } from '@/utils/apiError'

const router = useRouter()
const trip = useTripStore()
const { t, showGlassToast } = inject('fieldUi')

const products = ref([])
const selected = reactive({})
const notes = ref('')
const error = ref('')
const saving = ref(false)
const showPicker = ref(false)

onMounted(async () => {
  const { data } = await http.get('/products', { params: { activeOnly: true } })
  products.value = (data || []).filter((p) => p.status !== 'INACTIVE')
  products.value.slice(0, 3).forEach((p) => {
    selected[p.id] = { productId: p.id, name: p.name, qty: 10 }
  })
})

function togglePick(p) {
  if (selected[p.id]) delete selected[p.id]
  else selected[p.id] = { productId: p.id, name: p.name, qty: 1 }
}

function adjust(id, d) {
  if (!selected[id]) return
  selected[id].qty = Math.max(0, (selected[id].qty || 0) + d)
}

async function confirmLoad() {
  error.value = ''
  const lines = Object.values(selected).filter((l) => l.qty > 0)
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
      <div style="display: flex; justify-content: space-between; align-items: center">
        <label style="margin: 0">{{ t('loadProducts') }}</label>
        <button type="button" class="link-btn" @click="showPicker = !showPicker">{{ t('selectProducts') }}</button>
      </div>
      <div v-if="showPicker" class="prod-picker" style="margin-top: 0.55rem">
        <button
          v-for="p in products"
          :key="p.id"
          type="button"
          class="prod-pick"
          :class="{ 'is-selected': !!selected[p.id] }"
          @click="togglePick(p)"
        >
          {{ p.name }}
        </button>
      </div>
      <div v-for="line in Object.values(selected)" :key="line.productId" class="dm-row" style="margin-top: 0.55rem">
        <div class="dm-label"><strong>{{ line.name }}</strong></div>
        <div class="stepper">
          <button type="button" @click="adjust(line.productId, -1)">−</button>
          <strong>{{ line.qty }}</strong>
          <button type="button" @click="adjust(line.productId, 1)">+</button>
        </div>
      </div>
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
  </div>
</template>
