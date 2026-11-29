<script setup>
import { computed, inject, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useOrdersInboxStore } from '@/stores/ordersInbox'
import { useTripStore } from '@/stores/trip'

const router = useRouter()
const inbox = useOrdersInboxStore()
const trip = useTripStore()
const { t, openSheet } = inject('fieldUi')

const countLabel = computed(() => t('ordersNewCount', { n: inbox.unreadCount }))

function linesLabel(o) {
  const lines = o.lines || []
  if (!lines.length) return o.priority || 'NORMAL'
  return lines.map((l) => `${l.qty || l.quantity || 1} ${l.productName || ''}`.trim()).join(' · ')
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
        :class="{ 'is-delayed': o.status === 'DELAYED' }"
      >
        <div class="sale-row">
          <div>
            <strong>{{ o.customerName || 'Customer' }}</strong>
            <small>{{ t('orderFromAdmin') }} · {{ linesLabel(o) }}</small>
            <div style="margin-top: 0.25rem; display: flex; gap: 0.35rem; flex-wrap: wrap">
              <span class="badge" :class="o.priority === 'URGENT' ? 'badge-urgent' : 'badge-normal'">
                {{ o.priority === 'URGENT' ? t('orderUrgent') : t('orderNormal') }}
              </span>
              <span v-if="o.status === 'DELAYED'" class="badge badge-delayed">{{ t('orderDelayed') }}</span>
              <span v-if="o.expectedHours" class="muted" style="font-size: 0.7rem">{{ t('orderEta', { n: o.expectedHours }) }}</span>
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
