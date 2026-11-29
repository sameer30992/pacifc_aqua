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
  const loading = ref(false)

  const vanFullLeft = computed(() => {
    return lines.value
      .map((l) => {
        const left = Math.max(0, (l.qtyLifted || 0) - (l.qtyDelivered || 0))
        return left > 0 ? `${left} ${shortName(l.productName)}` : null
      })
      .filter(Boolean)
      .join(' · ') || '—'
  })

  function shortName(name) {
    const n = String(name || '')
    if (/20\s*l/i.test(n) || /jar/i.test(n)) return 'jar'
    if (/chill/i.test(n)) return 'ch'
    return n.split(' ')[0]?.toLowerCase() || 'item'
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
        state.value = 'loaded'
        tripId.value = data.id
        lines.value = (data.lines || []).map((l) => ({
          productId: l.productId,
          productName: l.productName,
          qtyLifted: l.qtyLifted || 0,
          qtyDelivered: l.qtyDelivered || 0,
          qtyReturnedFull: l.qtyReturnedFull || 0,
          qtyEmpties: l.qtyEmpties || 0,
        }))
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
      const row = lines.value.find((l) => l.productId === vl.productId)
      if (!row) continue
      row.qtyDelivered = (row.qtyDelivered || 0) + (vl.qtyDiya || 0)
      emptiesInVan.value += vl.qtyMila || 0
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
    persist()
    return data
  }

  function startNewTrip() {
    state.value = 'none'
    tripId.value = null
    lines.value = []
    cashInHand.value = 0
    emptiesInVan.value = 0
    persist()
  }

  hydrateLocal()

  return {
    state,
    tripId,
    lines,
    cashInHand,
    emptiesInVan,
    loading,
    vanFullLeft,
    refreshFromServer,
    confirmLoad,
    confirmReturn,
    recordVisitDelivery,
    startNewTrip,
  }
})
