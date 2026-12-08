<script setup>
import { inject, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import http from '@/api/http'
import CustomerCardChip from '@/components/CustomerCardChip.vue'
import PersonAvatar from '@/components/PersonAvatar.vue'
import FieldSkeleton from '@/components/FieldSkeleton.vue'

const router = useRouter()
const { t } = inject('fieldUi')
const q = ref('')
const rows = ref([])
const loading = ref(false)
let timer = null

function inr(n) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(n || 0)
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get('/customers', { params: { q: q.value || undefined } })
    rows.value = Array.isArray(data) ? data : data?.content || []
  } finally {
    loading.value = false
  }
}

watch(q, () => {
  clearTimeout(timer)
  timer = setTimeout(load, 250)
})

onMounted(load)
</script>

<template>
  <div class="screen active">
    <div class="ledger-head" style="margin-bottom: 0.55rem">
      <div>
        <h2 class="screen-title" style="margin: 0">{{ t('customers') }}</h2>
        <p class="muted" style="margin: 0">{{ t('customersHint') }}</p>
      </div>
      <button type="button" class="btn btn-primary btn-sm" @click="router.push({ name: 'helper-customer-form' })">
        {{ t('addCustomer') }}
      </button>
    </div>
    <input v-model="q" type="search" :placeholder="t('searchOther')" style="margin-bottom: 0.55rem" />
    <div class="list-card">
      <FieldSkeleton v-if="loading && !rows.length" variant="customer-row" :count="6" />
      <div v-for="c in rows" :key="c.id" class="sale-row has-avatar">
        <PersonAvatar
          type="customer"
          :name="c.name"
          :photo="c.avatarPath"
          :phone="c.phone"
          :address="c.cityArea"
          :card-no="c.cardNo"
          :balance="c.outstanding"
          size="sm"
        />
        <div>
          <span class="person-cell-name-row">
            <strong>{{ c.name || '(unnamed)' }}</strong>
            <CustomerCardChip :card-no="c.cardNo" />
          </span>
          <small v-if="Number(c.outstanding || 0)" class="muted">{{ inr(c.outstanding || 0) }}</small>
        </div>
      </div>
      <p v-if="!loading && !rows.length" class="muted" style="padding: 0.85rem; text-align: center">No customers</p>
    </div>
  </div>
</template>
