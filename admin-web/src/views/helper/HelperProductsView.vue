<script setup>
import { inject, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '@/api/http'
import { productIcon } from '@/utils/productIcon'

const router = useRouter()
const { t } = inject('fieldUi')
const rows = ref([])

function inr(n) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(n || 0)
}

onMounted(async () => {
  const { data } = await http.get('/products', { params: { activeOnly: true } })
  rows.value = (data || []).filter((p) => p.status !== 'INACTIVE')
})
</script>

<template>
  <div class="screen active">
    <button type="button" class="back-link" @click="router.push({ name: 'helper-more' })">← {{ t('more') }}</button>
    <h2 class="screen-title">{{ t('products') }}</h2>
    <p class="muted" style="margin-top: -0.25rem">{{ t('productsHint') }}</p>
    <div class="list-card">
      <div v-for="p in rows" :key="p.id" class="sale-row has-avatar">
        <img class="mobile-prod-icon" :src="productIcon(p)" alt="" />
        <div>
          <strong>{{ p.name }}</strong>
          <small>{{ p.category || p.unit }} · {{ t('stock') }} {{ p.stock ?? '—' }}</small>
        </div>
        <strong>{{ inr(p.defaultRate ?? p.rate) }}</strong>
      </div>
    </div>
  </div>
</template>
