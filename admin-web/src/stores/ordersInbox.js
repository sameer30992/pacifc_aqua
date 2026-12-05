import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import http from '@/api/http'

const DISMISS_KEY = 'pa_field_dismissed_orders'

function readDismissed() {
  try {
    return new Set(JSON.parse(localStorage.getItem(DISMISS_KEY) || '[]'))
  } catch {
    return new Set()
  }
}

function writeDismissed(set) {
  localStorage.setItem(DISMISS_KEY, JSON.stringify([...set]))
}

export const useOrdersInboxStore = defineStore('ordersInbox', () => {
  const orders = ref([])
  const dismissed = ref(readDismissed())
  const seenIds = ref(new Set())
  const loading = ref(false)
  const lastError = ref('')

  const visible = computed(() =>
    orders.value.filter((o) => !dismissed.value.has(String(o.id))),
  )

  const unreadCount = computed(
    () => visible.value.filter((o) => !seenIds.value.has(String(o.id))).length,
  )

  const latestUnread = computed(() => visible.value.find((o) => !seenIds.value.has(String(o.id))))

  function upsertOrder(order) {
    if (!order?.id) return
    const idx = orders.value.findIndex((o) => o.id === order.id)
    if (idx >= 0) orders.value[idx] = { ...orders.value[idx], ...order }
    else orders.value.unshift(order)
  }

  async function refresh() {
    loading.value = true
    lastError.value = ''
    try {
      const { data } = await http.get('/orders/mine')
      const list = Array.isArray(data) ? data : []
      orders.value = list.filter((o) => o.status === 'PENDING' || o.status === 'DELAYED')
    } catch (e) {
      lastError.value = e.response?.data?.message || 'Could not load orders'
    } finally {
      loading.value = false
    }
  }

  function markSeen() {
    visible.value.forEach((o) => seenIds.value.add(String(o.id)))
  }

  function dismiss(id) {
    dismissed.value.add(String(id))
    writeDismissed(dismissed.value)
    orders.value = orders.value.filter((o) => String(o.id) !== String(id))
  }

  function onCreatedEvent(evt) {
    if (!evt?.orderId) return
    upsertOrder({
      id: evt.orderId,
      customerId: evt.customerId,
      customerName: evt.customerName,
      scheduledAt: evt.scheduledAt,
      deliveryAddress: evt.deliveryAddress,
      mapLink: evt.mapLink,
      createdAt: evt.createdAt,
      status: 'PENDING',
      lines: [],
    })
    seenIds.value.delete(String(evt.orderId))
  }

  return {
    orders,
    visible,
    unreadCount,
    latestUnread,
    loading,
    lastError,
    refresh,
    markSeen,
    dismiss,
    onCreatedEvent,
    upsertOrder,
  }
})
