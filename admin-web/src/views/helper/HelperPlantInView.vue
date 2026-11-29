<script setup>
import { computed, inject, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useTripStore } from '@/stores/trip'
import { apiErrorMessage } from '@/utils/apiError'

const router = useRouter()
const trip = useTripStore()
const { t, showGlassToast } = inject('fieldUi')

const returns = reactive({})
const empties = ref(trip.emptiesInVan || 0)
const notes = ref('')
const error = ref('')
const saving = ref(false)

trip.lines.forEach((l) => {
  const expected = Math.max(0, (l.qtyLifted || 0) - (l.qtyDelivered || 0))
  returns[l.productId] = expected
})

const loadedLabel = computed(() =>
  trip.lines.map((l) => `${l.qtyLifted} ${l.productName}`).join(' · ') || '—',
)
const givenLabel = computed(() =>
  trip.lines.map((l) => `${l.qtyDelivered || 0} ${l.productName}`).join(' · ') || '—',
)

function adjust(id, d) {
  returns[id] = Math.max(0, (returns[id] || 0) + d)
}

async function confirmReturn() {
  if (trip.state !== 'loaded' || !trip.tripId) {
    error.value = t('tripNeedLoad')
    return
  }
  saving.value = true
  error.value = ''
  try {
    const lines = trip.lines.map((l) => ({
      productId: l.productId,
      qtyLifted: l.qtyLifted,
      qtyDelivered: l.qtyDelivered || 0,
      qtyReturnedFull: returns[l.productId] || 0,
      qtyEmpties: empties.value || 0,
      varianceNote: notes.value || null,
    }))
    await trip.confirmReturn(lines, notes.value)
    showGlassToast(t('closeTrip'), t('tripClosed'))
    router.push({ name: 'helper-home' })
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not close trip')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="screen active">
    <button type="button" class="back-link" @click="router.push({ name: 'helper-home' })">← {{ t('home') }}</button>
    <h2 class="screen-title">{{ t('plantInTitle') }}</h2>
    <p class="muted" style="margin: -0.35rem 0 0.65rem">{{ t('plantInHint') }}</p>
    <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>

    <div class="list-card" style="padding: 0.75rem">
      <strong>{{ t('tripSummary') }}</strong>
      <div class="balance-kpi" style="margin-top: 0.45rem"><span>{{ t('sumLoaded') }}</span><strong>{{ loadedLabel }}</strong></div>
      <div class="balance-kpi"><span>{{ t('sumGiven') }}</span><strong>{{ givenLabel }}</strong></div>
      <div class="balance-kpi"><span>{{ t('sumEmpty') }}</span><strong>{{ trip.emptiesInVan }}</strong></div>
      <div class="balance-kpi"><span>{{ t('sumCash') }}</span><strong>₹{{ trip.cashInHand }}</strong></div>
    </div>

    <div class="list-card" style="padding: 0.75rem; margin-top: 0.65rem">
      <label>{{ t('returnUnsold') }}</label>
      <div v-for="l in trip.lines" :key="l.productId" class="dm-row" style="margin-top: 0.45rem">
        <div class="dm-label">
          <strong>{{ l.productName }}</strong>
          <small>{{ t('expected') }} {{ Math.max(0, (l.qtyLifted || 0) - (l.qtyDelivered || 0)) }} · {{ t('adjustHint') }}</small>
        </div>
        <div class="stepper">
          <button type="button" @click="adjust(l.productId, -1)">−</button>
          <strong>{{ returns[l.productId] || 0 }}</strong>
          <button type="button" @click="adjust(l.productId, 1)">+</button>
        </div>
      </div>
    </div>

    <div class="form-field" style="margin-top: 0.65rem">
      <label>{{ t('returnEmpty') }}</label>
      <input v-model.number="empties" type="number" min="0" />
      <small class="muted">{{ t('emptyMatch') }}</small>
    </div>
    <div class="form-field">
      <label>{{ t('varianceNote') }}</label>
      <input v-model="notes" type="text" />
    </div>

    <div class="sticky-cta">
      <button type="button" class="full-btn" :disabled="saving || trip.state !== 'loaded'" @click="confirmReturn">
        {{ saving ? '…' : t('closeTrip') }}
      </button>
    </div>
  </div>
</template>
