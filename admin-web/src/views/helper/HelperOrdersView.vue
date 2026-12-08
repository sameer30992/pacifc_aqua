<script setup>
import { computed, inject, onMounted, reactive } from 'vue'
import { useRouter } from 'vue-router'
import http from '@/api/http'
import PersonAvatar from '@/components/PersonAvatar.vue'
import FieldSkeleton from '@/components/FieldSkeleton.vue'
import { useCustomersStore } from '@/stores/customers'
import { useOrdersInboxStore } from '@/stores/ordersInbox'
import { useTripStore } from '@/stores/trip'
import { onProductIconError, productIcon } from '@/utils/productIcon'

const router = useRouter()
const inbox = useOrdersInboxStore()
const trip = useTripStore()
const customersStore = useCustomersStore()
const { t, openSheet } = inject('fieldUi')
const productById = reactive({})

function customerPerson(o) {
  const c = customersStore.byId(o.customerId)
  return {
    name: c?.name || o.customerName || 'Customer',
    photo: c?.avatarPath || o.customerAvatarPath || '',
    phone: c?.phone || o.customerPhone || '',
    address: o.deliveryAddress || c?.cityArea || '',
    cardNo: c?.cardNo || '',
    balance: c?.outstanding,
  }
}

const countLabel = computed(() => t('ordersNewCount', { n: inbox.unreadCount }))

function lineIcon(line) {
  const catalog = productById[line.productId] || productById[String(line.productId)]
  return productIcon(
    catalog || {
      imagePath: line.imagePath,
      name: line.productName,
      productName: line.productName,
    },
  )
}

function lineQty(line) {
  return Number(line.qty ?? line.quantity ?? 1) || 1
}

function formatScheduled(o) {
  const raw = o.scheduledAt || o.createdAt
  if (!raw) return ''
  const d = new Date(raw)
  const day = d.toLocaleDateString('en-IN', { day: 'numeric', month: 'short' })
  const time = d
    .toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit', hour12: true })
    .toLowerCase()
  return `${day} · ${time}`
}

function orderAddress(o) {
  return String(o.deliveryAddress || customersStore.byId(o.customerId)?.cityArea || '').trim()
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
  try {
    const { data } = await http.get('/products', { params: { activeOnly: true } })
    ;(data || []).forEach((p) => {
      productById[p.id] = p
    })
  } catch {
    /* icons fall back */
  }
  await inbox.refresh()
  inbox.markSeen()
})
</script>

<template>
  <div class="screen active helper-orders">
    <div class="helper-orders-head">
      <div>
        <h2 class="screen-title">{{ t('orders') }}</h2>
        <p class="helper-orders-hint">{{ t('ordersHint') }}</p>
      </div>
      <button
        type="button"
        class="btn btn-primary btn-sm helper-orders-new"
        @click="router.push({ name: 'helper-order-form', query: { from: 'helper-orders' } })"
      >
        {{ t('fieldOrderNew') }}
      </button>
    </div>
    <p v-if="inbox.unreadCount" class="badge badge-pending helper-orders-badge">{{ countLabel }}</p>

    <div class="helper-orders-list">
      <FieldSkeleton v-if="inbox.loading && !inbox.visible.length" variant="order-row" :count="3" />
      <article v-for="o in inbox.visible" :key="o.id" class="order-card">
        <div class="order-card-head">
          <PersonAvatar type="customer" v-bind="customerPerson(o)" size="lg" />
          <div class="order-card-who">
            <strong>{{ o.customerName || 'Customer' }}</strong>
            <small>{{ t('orderFromAdmin') }}</small>
            <span v-if="formatScheduled(o)" class="order-card-when">
              {{ t('orderScheduled') }} · {{ formatScheduled(o) }}
            </span>
          </div>
        </div>

        <ul v-if="(o.lines || []).length" class="order-card-products" aria-label="Products">
          <li v-for="(line, idx) in o.lines" :key="`${o.id}-${line.productId || idx}`">
            <img
              class="order-prod-icon"
              :src="lineIcon(line)"
              :alt="line.productName || ''"
              @error="onProductIconError"
            />
            <span class="order-prod-name">{{ line.productName || 'Product' }}</span>
            <strong class="order-prod-qty">×{{ lineQty(line) }}</strong>
          </li>
        </ul>
        <p v-else class="order-card-empty-lines">{{ t('orderFromAdmin') }}</p>

        <div v-if="orderAddress(o)" class="order-card-meta">
          <span class="order-meta-ico" aria-hidden="true">
            <svg viewBox="0 0 24 24">
              <path
                fill="none"
                stroke="currentColor"
                stroke-width="1.9"
                stroke-linecap="round"
                stroke-linejoin="round"
                d="M12 21s7-5.4 7-11a7 7 0 1 0-14 0c0 5.6 7 11 7 11Z"
              />
              <circle cx="12" cy="10" r="2.4" fill="none" stroke="currentColor" stroke-width="1.9" />
            </svg>
          </span>
          <span>{{ orderAddress(o) }}</span>
        </div>

        <a
          v-if="o.mapLink"
          class="order-map-btn"
          :href="o.mapLink"
          target="_blank"
          rel="noopener noreferrer"
        >
          <span class="order-meta-ico" aria-hidden="true">
            <svg viewBox="0 0 24 24">
              <path
                fill="none"
                stroke="currentColor"
                stroke-width="1.9"
                stroke-linecap="round"
                stroke-linejoin="round"
                d="M9 4.5 3.5 6.5v13L9 17.5l6 2 5.5-2v-13L15 6.5 9 4.5Z"
              />
              <path
                fill="none"
                stroke="currentColor"
                stroke-width="1.9"
                stroke-linecap="round"
                stroke-linejoin="round"
                d="M9 4.5v13M15 6.5v13"
              />
            </svg>
          </span>
          {{ t('orderOpenMaps') }}
        </a>

        <button type="button" class="full-btn order-start-btn" @click="startVisit(o)">
          {{ t('orderStartVisit') }}
        </button>
      </article>

      <p v-if="!inbox.loading && !inbox.visible.length" class="helper-orders-empty">
        {{ t('noOrders') }}
      </p>
    </div>
  </div>
</template>
