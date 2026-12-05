<script setup>
import { computed, inject, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import PersonAvatar from '@/components/PersonAvatar.vue'
import { useCustomersStore } from '@/stores/customers'
import { useOrdersInboxStore } from '@/stores/ordersInbox'
import { useTripStore } from '@/stores/trip'

const router = useRouter()
const inbox = useOrdersInboxStore()
const trip = useTripStore()
const customersStore = useCustomersStore()
const { t, openSheet } = inject('fieldUi')

function customerPerson(o) {
  const c = customersStore.byId(o.customerId)
  return {
    name: c?.name || o.customerName || 'Customer',
    photo: c?.avatarPath || o.customerAvatarPath || '',
    phone: c?.phone || '',
    address: c?.cityArea || o.deliveryAddress || '',
    cardNo: c?.cardNo || '',
    balance: c?.outstanding,
  }
}

const countLabel = computed(() => t('ordersNewCount', { n: inbox.unreadCount }))

function linesLabel(o) {
  const lines = o.lines || []
  if (!lines.length) return t('orderFromAdmin')
  return lines.map((l) => `${l.qty || l.quantity || 1} ${l.productName || ''}`.trim()).join(' · ')
}

function formatScheduled(o) {
  const raw = o.scheduledAt || o.createdAt
  if (!raw) return ''
  const d = new Date(raw)
  const day = d.toLocaleDateString('en-IN', { day: 'numeric', month: 'short' })
  const time = d.toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit', hour12: true }).toLowerCase()
  return `${day} · ${time}`
}

function startVisit(o) {
  if (trip.state !== 'loaded') {
    openSheet(t('plantOutTitle'), t('needLoadAlert'), () => router.push({ name: 'helper-plant-out' }))
    return
  }
  router.push({
    name: 'helper-visit',
    query: { customerId: o.customerId, orderId: o.id },
  })
}

onMounted(async () => {
  customersStore.ensureLoaded().catch(() => {})
  await inbox.refresh()
  inbox.markSeen()
})
</script>

<template>
  <div class="screen active">
    <h2 class="screen-title">{{ t('orders') }}</h2>
    <p class="muted" style="margin-top: -0.25rem">{{ t('ordersHint') }}</p>
    <p v-if="inbox.unreadCount" class="badge badge-pending" style="margin: 0.35rem 0">{{ countLabel }}</p>

    <div class="list-card">
      <article
        v-for="o in inbox.visible"
        :key="o.id"
        class="order-notif"
      >
        <div class="sale-row">
          <div class="home-visit-who" style="display: flex; align-items: center; gap: 0.55rem">
            <PersonAvatar type="customer" v-bind="customerPerson(o)" size="sm" />
            <div>
            <strong>{{ o.customerName || 'Customer' }}</strong>
            <small>{{ t('orderFromAdmin') }} · {{ linesLabel(o) }}</small>
            <div style="margin-top: 0.35rem; display: grid; gap: 0.2rem">
              <span v-if="formatScheduled(o)" class="muted" style="font-size: 0.72rem">
                {{ t('orderScheduled') }} · {{ formatScheduled(o) }}
              </span>
              <span v-if="o.deliveryAddress" style="font-size: 0.78rem; font-weight: 650">
                {{ o.deliveryAddress }}
              </span>
              <a
                v-if="o.mapLink"
                class="order-map-link"
                :href="o.mapLink"
                target="_blank"
                rel="noopener noreferrer"
              >
                {{ t('orderOpenMaps') }}
              </a>
            </div>
            </div>
          </div>
        </div>
        <div style="display: flex; gap: 0.45rem; padding: 0 0.75rem 0.75rem">
          <button type="button" class="btn btn-primary btn-sm" @click="startVisit(o)">{{ t('orderStartVisit') }}</button>
          <button type="button" class="btn btn-ghost btn-sm" @click="inbox.dismiss(o.id)">{{ t('orderDismiss') }}</button>
        </div>
      </article>
      <p v-if="!inbox.visible.length" class="muted" style="padding: 0.85rem; text-align: center">{{ t('noOrders') }}</p>
    </div>
  </div>
</template>

<style scoped>
.order-map-link {
  display: inline-flex;
  align-items: center;
  width: fit-content;
  margin-top: 0.1rem;
  font-size: 0.75rem;
  font-weight: 750;
  color: var(--primary, #7c6cf0);
  text-decoration: none;
}
.order-map-link:active {
  opacity: 0.75;
}
</style>
