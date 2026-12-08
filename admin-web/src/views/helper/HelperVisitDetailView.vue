<script setup>
import { computed, inject, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import http from '@/api/http'
import PersonAvatar from '@/components/PersonAvatar.vue'
import ProductQtyPills from '@/components/ProductQtyPills.vue'
import FieldSkeleton from '@/components/FieldSkeleton.vue'
import { useCustomersStore } from '@/stores/customers'
import { apiErrorMessage } from '@/utils/apiError'

const route = useRoute()
const router = useRouter()
const customersStore = useCustomersStore()
const { t, showGlassToast } = inject('fieldUi')

const visit = ref(null)
const loading = ref(true)
const mode = ref('CASH')
const amount = ref(0)
const error = ref('')
const saving = ref(false)
const productById = reactive({})

const balance = computed(() => Number(visit.value?.balance || 0))

const customerPerson = computed(() => {
  const v = visit.value
  if (!v) return {}
  const c = customersStore.byId(v.customerId)
  return {
    name: c?.name || v.customerName || '',
    photo: c?.avatarPath || v.customerAvatarPath || '',
    phone: c?.phone || v.customerPhone || '',
    address: c?.cityArea || v.customerArea || '',
    cardNo: c?.cardNo || v.customerCardNo || '',
    balance: c?.outstanding,
  }
})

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
    const { data } = await http.get('/visits', { params: { page: 0, size: 100 } })
    const items = data?.content || data?.items || []
    visit.value = items.find((v) => String(v.id) === String(route.params.id)) || null
    amount.value = Number(visit.value?.balance || 0)
  } finally {
    loading.value = false
  }
}

async function savePayment() {
  if (!visit.value || balance.value <= 0) return
  saving.value = true
  error.value = ''
  try {
    const { data } = await http.post(`/visits/${visit.value.id}/payments`, {
      amount: Number(amount.value) || 0,
      mode: mode.value,
    })
    visit.value = data
    showGlassToast(t('savePayment'))
  } catch (e) {
    error.value = apiErrorMessage(e, 'Payment failed')
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  customersStore.ensureLoaded().catch(() => {})
  try {
    const { data } = await http.get('/products', { params: { activeOnly: true } })
    ;(data || []).forEach((p) => {
      productById[p.id] = p
    })
  } catch {
    /* icons fall back to name heuristics */
  }
  await load()
})
</script>

<template>
  <div class="screen active">
    <button type="button" class="back-link" @click="router.push({ name: 'helper-visits' })">{{ t('myVisits') }}</button>
    <FieldSkeleton v-if="loading" variant="detail" />
    <template v-else-if="visit">
      <h2 class="screen-title">{{ visit.visitNo }}</h2>
      <div class="list-card" style="padding: 0.75rem">
        <div class="sale-row has-avatar" style="padding: 0 0 0.65rem; margin-bottom: 0.35rem; border-bottom: 1px solid rgba(15, 23, 42, 0.08)">
          <PersonAvatar type="customer" v-bind="customerPerson" size="md" />
          <div>
            <strong>{{ visit.customerName }}</strong>
            <small>{{ t('customer') }}</small>
          </div>
        </div>
        <div class="balance-kpi"><span>{{ t('status') }}</span><strong>{{ visit.paymentStatus }}</strong></div>
        <div class="balance-kpi"><span>{{ t('total') }}</span><strong>{{ inr(visit.amountTotal) }}</strong></div>
        <div class="balance-kpi"><span>{{ t('balance') }}</span><strong>{{ inr(visit.balance) }}</strong></div>
      </div>
      <div class="list-card" style="padding: 0.75rem; margin-top: 0.55rem">
        <ProductQtyPills :visit="visit" :products="productById" />
      </div>
      <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
      <div v-if="balance > 0" class="list-card" style="padding: 0.75rem; margin-top: 0.55rem">
        <strong>{{ t('recordPayment') }}</strong>
        <div class="modes modes-tight" style="margin: 0.45rem 0">
          <button type="button" :class="{ active: mode === 'CASH' }" @click="mode = 'CASH'">Cash</button>
          <button type="button" :class="{ active: mode === 'UPI' }" @click="mode = 'UPI'">UPI</button>
          <button type="button" :class="{ active: mode === 'BANK' }" @click="mode = 'BANK'">Bank</button>
        </div>
        <label class="form-field" style="margin-top: 0.35rem">
          <span class="sr-only">{{ t('amountCollected') }}</span>
          <input v-model.number="amount" type="number" min="0" inputmode="numeric" />
        </label>
        <button type="button" class="full-btn" style="margin-top: 0.55rem" :disabled="saving" @click="savePayment">
          {{ t('savePayment') }}
        </button>
      </div>
      <p v-else class="muted" style="margin-top: 0.75rem">{{ t('fullyPaid') }}</p>
    </template>
    <p v-else-if="!loading" class="muted">Visit not found</p>
  </div>
</template>
