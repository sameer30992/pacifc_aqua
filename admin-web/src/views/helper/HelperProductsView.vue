<script setup>
import { computed, inject, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '@/api/http'
import { useTripStore } from '@/stores/trip'
import { onProductIconError, productIcon } from '@/utils/productIcon'
import FieldSkeleton from '@/components/FieldSkeleton.vue'

const router = useRouter()
const { t } = inject('fieldUi')
const trip = useTripStore()
const catalog = ref([])
const loading = ref(true)

function inr(n) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(n || 0)
}

const vanLeftById = computed(() => {
  const map = new Map()
  for (const l of trip.lines || []) {
    const pid = Number(l.productId)
    const left = Math.max(0, (l.qtyLifted || 0) - (l.qtyDelivered || 0))
    if ((l.qtyLifted || 0) > 0) map.set(pid, left)
  }
  return map
})

const rows = computed(() => {
  const loaded = trip.state === 'loaded'
  if (!loaded) {
    return (catalog.value || []).map((p) => ({
      ...p,
      vanLeft: null,
    }))
  }
  return (catalog.value || [])
    .filter((p) => vanLeftById.value.has(Number(p.id)))
    .map((p) => ({
      ...p,
      vanLeft: vanLeftById.value.get(Number(p.id)) ?? 0,
    }))
})

const hint = computed(() =>
  trip.state === 'loaded' ? t('productsVanHint') : t('productsHint'),
)

onMounted(async () => {
  loading.value = true
  try {
    await trip.refreshFromServer().catch(() => {})
    const { data } = await http.get('/products', { params: { activeOnly: true } })
    catalog.value = (data || []).filter((p) => p.status !== 'INACTIVE')
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div class="screen active">
    <button type="button" class="back-link" @click="router.push({ name: 'helper-more' })">{{ t('more') }}</button>
    <h2 class="screen-title">{{ t('products') }}</h2>
    <p class="muted" style="margin-top: -0.25rem">{{ hint }}</p>
    <div class="list-card">
      <FieldSkeleton v-if="loading && !rows.length" variant="product-line" :count="5" />
      <div v-for="p in rows" :key="p.id" class="sale-row has-avatar">
        <img class="mobile-prod-icon" :src="productIcon(p)" alt="" @error="onProductIconError" />
        <div>
          <strong>{{ p.name }}</strong>
          <small v-if="p.vanLeft != null">
            {{ p.unit || '—' }} · {{ t('stockLeft') }} {{ p.vanLeft }}
          </small>
          <small v-else>{{ p.unit || '—' }} · {{ t('loadToSeeVan') }}</small>
        </div>
        <strong>{{ inr(p.defaultRate ?? p.rate) }}</strong>
      </div>
      <p v-if="!loading && !rows.length" class="muted" style="padding: 0.85rem; text-align: center; margin: 0">
        {{ trip.state === 'loaded' ? t('noStockLeft') : t('needLoadAlert') }}
      </p>
    </div>
  </div>
</template>
