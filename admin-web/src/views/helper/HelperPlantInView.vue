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

const returns = reactive({})
const empties = ref(trip.emptiesInVan || 0)
const notes = ref('')
const error = ref('')
const saving = ref(false)
const productById = reactive({})

function expectedFor(l) {
  return Math.max(0, (l.qtyLifted || 0) - (l.qtyDelivered || 0))
}

function syncReturnsFromTrip() {
  Object.keys(returns).forEach((k) => delete returns[k])
  trip.lines.forEach((l) => {
    returns[l.productId] = expectedFor(l)
  })
  empties.value = trip.emptiesInVan || 0
}

syncReturnsFromTrip()

onMounted(async () => {
  await trip.refreshFromServer()
  syncReturnsFromTrip()
  try {
    const { data } = await http.get('/products', { params: { activeOnly: true } })
    ;(data || []).forEach((p) => {
      productById[p.id] = p
    })
  } catch {
    /* icons fall back */
  }
})

function lineIcon(l) {
  return productIcon(productById[l.productId] || { imagePath: l.imagePath, name: l.productName })
}

const unsoldLines = computed(() => trip.lines.filter((l) => expectedFor(l) > 0))
const hasUnsold = computed(() => unsoldLines.value.length > 0)
const cashLabel = computed(() =>
  new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(trip.cashInHand || 0),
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
  <div class="screen active plant-in">
    <button type="button" class="back-link" @click="router.push({ name: 'helper-home' })">← {{ t('home') }}</button>
    <h2 class="screen-title">{{ t('plantInTitle') }}</h2>
    <p class="plant-in-hint">{{ t('plantInHint') }}</p>
    <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>

    <section class="plant-in-summary" aria-label="Trip summary">
      <header class="plant-in-summary-head">
        <span>{{ t('tripSummary') }}</span>
        <em v-if="!hasUnsold">{{ t('allSold') }}</em>
      </header>

      <div class="plant-in-row">
        <span class="plant-in-k">{{ t('sumLoaded') }}</span>
        <div class="plant-in-prods" role="list">
          <span
            v-for="l in trip.lines"
            :key="`l-${l.productId}`"
            class="prod-cell"
            role="listitem"
            :title="l.productName"
            :aria-label="`${l.productName} ×${l.qtyLifted || 0}`"
          >
            <img :src="lineIcon(l)" :alt="l.productName || ''" />
            <b>×{{ l.qtyLifted || 0 }}</b>
          </span>
          <span v-if="!trip.lines.length" class="plant-in-none">—</span>
        </div>
      </div>
      <div class="plant-in-row">
        <span class="plant-in-k">{{ t('sumGiven') }}</span>
        <div class="plant-in-prods" role="list">
          <span
            v-for="l in trip.lines"
            :key="`g-${l.productId}`"
            class="prod-cell"
            role="listitem"
            :title="l.productName"
            :aria-label="`${l.productName} ×${l.qtyDelivered || 0}`"
          >
            <img :src="lineIcon(l)" :alt="l.productName || ''" />
            <b>×{{ l.qtyDelivered || 0 }}</b>
          </span>
          <span v-if="!trip.lines.length" class="plant-in-none">—</span>
        </div>
      </div>
      <div v-if="hasUnsold" class="plant-in-row">
        <span class="plant-in-k">{{ t('sumLeft') }}</span>
        <div class="plant-in-prods" role="list">
          <span
            v-for="l in unsoldLines"
            :key="`x-${l.productId}`"
            class="prod-cell is-left"
            role="listitem"
            :title="l.productName"
            :aria-label="`${l.productName} ×${expectedFor(l)}`"
          >
            <img :src="lineIcon(l)" :alt="l.productName || ''" />
            <b>×{{ expectedFor(l) }}</b>
          </span>
        </div>
      </div>

      <div class="plant-in-stats">
        <div>
          <span>{{ t('sumEmpty') }}</span>
          <strong>{{ trip.emptiesInVan || 0 }}</strong>
        </div>
        <div>
          <span>{{ t('sumCash') }}</span>
          <strong>{{ cashLabel }}</strong>
        </div>
      </div>
    </section>

    <section v-if="hasUnsold" class="plant-in-card">
      <p class="plant-in-card-title">{{ t('returnUnsold') }}</p>
      <div v-for="l in unsoldLines" :key="l.productId" class="plant-in-return-row">
        <img class="mobile-prod-icon" :src="lineIcon(l)" alt="" />
        <div class="plant-in-return-meta">
          <span>{{ l.productName }}</span>
          <small>{{ t('expected') }} {{ expectedFor(l) }}</small>
        </div>
        <div class="h-stepper" :aria-label="`Return ${l.productName}`">
          <button type="button" @click="adjust(l.productId, -1)">−</button>
          <strong class="stepper-val">{{ returns[l.productId] || 0 }}</strong>
          <button type="button" @click="adjust(l.productId, 1)">+</button>
        </div>
      </div>
    </section>

    <p v-else class="plant-in-all-sold">{{ t('allSoldDetail') }}</p>

    <div class="plant-in-fields">
      <label class="plant-in-field">
        <span>{{ t('returnEmpty') }}</span>
        <input v-model.number="empties" type="number" min="0" inputmode="numeric" />
      </label>
      <label class="plant-in-field">
        <span>{{ t('varianceNote') }}</span>
        <input v-model="notes" type="text" :placeholder="t('optionalNote')" />
      </label>
    </div>

    <div class="sticky-cta">
      <button type="button" class="full-btn" :disabled="saving || trip.state !== 'loaded'" @click="confirmReturn">
        {{ saving ? '…' : t('closeTrip') }}
      </button>
    </div>
  </div>
</template>
