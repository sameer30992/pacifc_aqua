<script setup>
import { inject, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '@/api/http'
import PaAvatar from '@/components/PaAvatar.vue'

const router = useRouter()
const { t } = inject('fieldUi')
const filter = ref('today')
const rows = ref([])
const loading = ref(false)

function inr(n) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(n || 0)
}

function range() {
  const now = new Date()
  const to = now.toISOString().slice(0, 10)
  if (filter.value === 'all') return { from: undefined, to: undefined }
  if (filter.value === 'week') {
    const d = new Date(now)
    d.setDate(d.getDate() - 7)
    return { from: d.toISOString().slice(0, 10), to }
  }
  return { from: to, to }
}

async function load() {
  loading.value = true
  try {
    const { from, to } = range()
    const { data } = await http.get('/visits', { params: { from, to, page: 0, size: 50 } })
    rows.value = data?.content || data?.items || []
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="screen active">
    <h2 class="screen-title">{{ t('myVisits') }}</h2>
    <div class="modes modes-tight" style="margin-bottom: 0.65rem">
      <button type="button" :class="{ active: filter === 'today' }" @click="filter = 'today'; load()">{{ t('filterToday') }}</button>
      <button type="button" :class="{ active: filter === 'week' }" @click="filter = 'week'; load()">{{ t('filterWeek') }}</button>
      <button type="button" :class="{ active: filter === 'all' }" @click="filter = 'all'; load()">{{ t('filterAll') }}</button>
    </div>
    <div class="list-card">
      <button
        v-for="v in rows"
        :key="v.id"
        type="button"
        class="sale-row tap-row has-avatar"
        @click="router.push({ name: 'helper-visit-detail', params: { id: v.id } })"
      >
        <PaAvatar :name="v.customerName" size="sm" />
        <div>
          <strong>{{ v.customerName }}</strong>
          <small>{{ v.visitNo }} · {{ v.paymentStatus }}</small>
        </div>
        <strong>{{ inr(v.amountTotal) }}</strong>
      </button>
      <p v-if="!loading && !rows.length" class="muted" style="padding: 0.85rem; text-align: center">No visits</p>
    </div>
  </div>
</template>
