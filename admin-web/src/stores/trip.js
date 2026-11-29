import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import http from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const TRIP_KEY = 'pa_field_trip'

function loadLocal() {
  try {
    return JSON.parse(localStorage.getItem(TRIP_KEY) || 'null')
  } catch {
    return null
  }
}

export const useTripStore = defineStore('trip', () => {
  const state = ref('none') // none | loaded | closed
  const tripId = ref(null)
  const lines = ref([]) // { productId, productName, qtyLifted, qtyDelivered, qtyReturnedFull, qtyEmpties }
  const cashInHand = ref(0)
  const emptiesInVan = ref(0)
  const startedAt = ref(null)
  const loading = ref(false)

  const vanLeftItems = computed(() =>
    lines.value
      .map((l) => {
        const qty = Math.max(0, (l.qtyLifted || 0) - (l.qtyDelivered || 0))
        return qty > 0
          ? {
              key: l.productId,
              productId: l.productId,
              productName: l.productName,
              qty,
              label: shortName(l.productName),
            }
          : null
      })
      .filter(Boolean),
  )

  const vanFullLeft = computed(
    () => vanLeftItems.value.map((l) => `${l.qty} ${l.label}`).join(' · ') || '—',
  )

  const stockLeftTotal = computed(() =>
    vanLeftItems.value.reduce((sum, item) => sum + (item.qty || 0), 0),
  )

  function shortName(name) {
    const n = String(name || '').trim()
    if (/chill/i.test(n)) return 'Chilled'
    if (/dispens/i.test(n)) return 'Dispenser'
    if (/pouch/i.test(n)) return 'Pouch'
    const ml = n.match(/(\d+)\s*ml/i)
    if (ml) return `${ml[1]} ml`
    const litres = n.match(/(\d+)\s*l/i)
    if (litres) return `${litres[1]}L`
    return n.split(' ')[0] || 'Item'
  }

  function persist() {
    localStorage.setItem(
      TRIP_KEY,
      JSON.stringify({
        state: state.value,
        tripId: tripId.value,
        lines: lines.value,
        cashInHand: cashInHand.value,
        emptiesInVan: emptiesInVan.value,
        startedAt: startedAt.value,
      }),
    )
  }

  function hydrateLocal() {
    const local = loadLocal()
    if (!local) return
    state.value = local.state || 'none'
    tripId.value = local.tripId || null
    lines.value = local.lines || []
    cashInHand.value = local.cashInHand || 0
    emptiesInVan.value = local.emptiesInVan || 0
    startedAt.value = local.startedAt || null
  }

  async function refreshFromServer() {
    loading.value = true
    try {
      const { data, status } = await http.get('/plant-trips/mine/open', {
        validateStatus: (s) => s === 200 || s === 204,
      })
      if (status === 204 || !data) {
        if (state.value === 'loaded') {
          /* keep closed local until new trip */
        } else if (state.value !== 'closed') {
          state.value = 'none'
          tripId.value = null
          lines.value = []
        }
      } else {
        const sameTrip = Number(tripId.value) === Number(data.id)
        const prevByProduct = new Map(
          (sameTrip ? lines.value : []).map((l) => [Number(l.productId), l]),
        )
        state.value = 'loaded'
        tripId.value = data.id
        startedAt.value = data.startedAt || null
        lines.value = (data.lines || []).map((l) => {
          const prev = prevByProduct.get(Number(l.productId))
          const serverDelivered = l.qtyDelivered || 0
          // Keep local progress if refresh races ahead of server (or older API)
          const localDelivered = prev?.qtyDelivered || 0
          return {
            productId: Number(l.productId),
            productName: l.productName,
            qtyLifted: l.qtyLifted || 0,
            qtyDelivered: Math.max(serverDelivered, localDelivered),
            qtyReturnedFull: l.qtyReturnedFull || 0,
            qtyEmpties: Math.max(l.qtyEmpties || 0, prev?.qtyEmpties || 0),
          }
        })
      }
      persist()
    } finally {
      loading.value = false
    }
  }

  async function confirmLoad(payloadLines, notes) {
    const auth = useAuthStore()
    const body = {
      helperId: auth.user.id,
      notes: notes || null,
      lines: payloadLines.map((l) => ({
        productId: l.productId,
        qtyLifted: l.qty,
        qtyDelivered: 0,
        qtyReturnedFull: 0,
        qtyEmpties: 0,
      })),
    }
    const { data } = await http.post('/plant-trips', body)
    state.value = 'loaded'
    tripId.value = data.id
    startedAt.value = data.startedAt || new Date().toISOString()
    lines.value = (data.lines || []).map((l) => ({
      productId: l.productId,
      productName: l.productName,
      qtyLifted: l.qtyLifted || 0,
      qtyDelivered: 0,
      qtyReturnedFull: 0,
      qtyEmpties: 0,
    }))
    cashInHand.value = 0
    emptiesInVan.value = 0
    persist()
    return data
  }

  function recordVisitDelivery(visitLines, paidAmount) {
    if (state.value !== 'loaded') return
    for (const vl of visitLines || []) {
      const pid = Number(vl.productId)
      const row = lines.value.find((l) => Number(l.productId) === pid)
      if (!row) continue
      row.qtyDelivered = (row.qtyDelivered || 0) + (Number(vl.qtyDiya) || 0)
      emptiesInVan.value += Number(vl.qtyMila) || 0
    }
    cashInHand.value += Number(paidAmount) || 0
    persist()
  }

  async function confirmReturn(returnLines, notes) {
    if (!tripId.value) throw new Error('No open trip')
    const body = {
      notes: notes || null,
      lines: returnLines.map((l) => ({
        productId: l.productId,
        qtyLifted: l.qtyLifted || 0,
        qtyDelivered: l.qtyDelivered || 0,
        qtyReturnedFull: l.qtyReturnedFull || 0,
        qtyEmpties: l.qtyEmpties || 0,
        varianceNote: l.varianceNote || null,
      })),
    }
    const { data } = await http.post(`/plant-trips/${tripId.value}/close`, body)
    state.value = 'closed'
    cashInHand.value = 0
    emptiesInVan.value = 0
    persist()
    return data
  }

  function startNewTrip() {
    state.value = 'none'
    tripId.value = null
    lines.value = []
    cashInHand.value = 0
    emptiesInVan.value = 0
    startedAt.value = null
    persist()
  }

  hydrateLocal()

  return {
    state,
    tripId,
    lines,
    cashInHand,
    emptiesInVan,
    startedAt,
    loading,
    vanFullLeft,
    vanLeftItems,
    stockLeftTotal,
    refreshFromServer,
    confirmLoad,
    confirmReturn,
    recordVisitDelivery,
    startNewTrip,
  }
})
