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
  const tripId = ref(null) // rolling session id OR legacy plant trip id
  const rollingId = ref(null)
  const rollingName = ref('')
  const mode = ref('legacy') // rolling | legacy
  const lockUserId = ref(null)
  const lockUserName = ref('')
  const nextStop = ref(null)
  const lines = ref([]) // { productId, productName, qtyLifted, qtyDelivered, qtyReturnedFull, qtyEmpties }
  const cashInHand = ref(0)
  const emptiesInVan = ref(0)
  const startedAt = ref(null)
  const loading = ref(false)
  let refreshPromise = null

  const vanLeftItems = computed(() => {
    // After plant return the van is empty — don't keep showing pre-close leftover.
    if (state.value !== 'loaded') return []
    return lines.value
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
      .filter(Boolean)
  })

  const vanFullLeft = computed(
    () => vanLeftItems.value.map((l) => `${l.qty} ${l.label}`).join(' · ') || '—',
  )

  const stockLeftTotal = computed(() =>
    vanLeftItems.value.reduce((sum, item) => sum + (item.qty || 0), 0),
  )

  const lockHeldByOther = computed(() => {
    const auth = useAuthStore()
    if (!lockUserId.value || !auth.user?.id) return false
    return Number(lockUserId.value) !== Number(auth.user.id)
  })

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
        rollingId: rollingId.value,
        rollingName: rollingName.value,
        mode: mode.value,
        lockUserId: lockUserId.value,
        lockUserName: lockUserName.value,
        nextStop: nextStop.value,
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
    rollingId.value = local.rollingId || null
    rollingName.value = local.rollingName || ''
    mode.value = local.mode || 'legacy'
    lockUserId.value = local.lockUserId || null
    lockUserName.value = local.lockUserName || ''
    nextStop.value = local.nextStop || null
    lines.value = local.lines || []
    cashInHand.value = local.cashInHand || 0
    emptiesInVan.value = local.emptiesInVan || 0
    startedAt.value = local.startedAt || null
  }

  function applySession(session, meta = {}) {
    if (!session) return
    const sameTrip = Number(tripId.value) === Number(session.id)
    const prevByProduct = new Map(
      (sameTrip ? lines.value : []).map((l) => [Number(l.productId), l]),
    )
    state.value = session.status === 'CLOSED' ? 'closed' : 'loaded'
    mode.value = 'rolling'
    tripId.value = session.id
    rollingId.value = session.rollingId ?? meta.rollingId ?? rollingId.value
    if (meta.rollingName) rollingName.value = meta.rollingName
    startedAt.value = session.startedAt || startedAt.value
    lockUserId.value = session.loadLockUserId || null
    lockUserName.value = session.loadLockUserName || ''
    lines.value = (session.lines || []).map((l) => {
      const prev = prevByProduct.get(Number(l.productId))
      const serverDelivered = l.qtyDelivered || 0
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

  function applyNextStopPayload(data) {
    if (!data || data.message) {
      nextStop.value = null
      return false
    }
    rollingId.value = data.rollingId || rollingId.value
    rollingName.value = data.rollingName || rollingName.value
    nextStop.value = data.customerId
      ? {
          stopId: data.stopId,
          sortOrder: data.sortOrder,
          remainingStops: data.remainingStops,
          totalStops: data.totalStops,
          customerId: data.customerId,
          customerName: data.customerName,
          customerPhone: data.customerPhone,
          products: data.products || [],
        }
      : {
          stopId: null,
          sortOrder: data.sortOrder,
          remainingStops: data.remainingStops || 0,
          totalStops: data.totalStops || 0,
          customerId: null,
          customerName: null,
          customerPhone: null,
          products: [],
        }
    if (data.openSession) {
      applySession(data.openSession, {
        rollingId: data.rollingId,
        rollingName: data.rollingName,
      })
    }
    return true
  }

  /** Hydrate van from a legacy plant trip. keepRolling preserves queue assignment. */
  function applyPlantTrip(data, { keepRolling = false } = {}) {
    if (!data) return
    const sameTrip = Number(tripId.value) === Number(data.id)
    const prevByProduct = new Map(
      (sameTrip ? lines.value : []).map((l) => [Number(l.productId), l]),
    )
    state.value = 'loaded'
    // Return/close must hit plant-trips API while van is a plant trip
    mode.value = 'legacy'
    tripId.value = data.id
    startedAt.value = data.startedAt || startedAt.value
    if (!keepRolling) {
      nextStop.value = null
      rollingId.value = null
      rollingName.value = ''
    }
    lockUserId.value = null
    lockUserName.value = ''
    lines.value = (data.lines || []).map((l) => {
      const prev = prevByProduct.get(Number(l.productId))
      const serverDelivered = l.qtyDelivered || 0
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

  async function refreshFromServer() {
    if (refreshPromise) return refreshPromise
    refreshPromise = (async () => {
      loading.value = true
      try {
        const next = await http.get('/rollings/mine/next-stop', {
          validateStatus: (s) => s === 200 || s === 204,
        })
        if (next.status === 200 && next.data && !next.data.message) {
          applyNextStopPayload(next.data)
          if (!next.data.openSession) {
            // No LOADED rolling session — clear stale rolling session id, then fall through
            // to legacy plant-trip hydrate while keeping rollingId/nextStop for the queue.
            if (mode.value === 'rolling' && state.value !== 'closed') {
              tripId.value = null
              lockUserId.value = null
              lockUserName.value = ''
            }
            const plant = await http.get('/plant-trips/mine/open', {
              validateStatus: (s) => s === 200 || s === 204,
            })
            if (plant.status === 200 && plant.data) {
              applyPlantTrip(plant.data, { keepRolling: true })
            } else if (state.value === 'closed') {
              /* keep closed until new trip */
            } else if (mode.value === 'rolling') {
              state.value = 'none'
              lines.value = []
              mode.value = 'rolling'
            }
          }
          persist()
          return
        }

        // Fallback: legacy plant trip (no rolling assignment)
        const { data, status } = await http.get('/plant-trips/mine/open', {
          validateStatus: (s) => s === 200 || s === 204,
        })
        mode.value = 'legacy'
        nextStop.value = null
        rollingId.value = null
        rollingName.value = ''
        lockUserId.value = null
        lockUserName.value = ''
        if (status === 204 || !data) {
          if (state.value === 'loaded') {
            /* keep closed local until new trip */
          } else if (state.value !== 'closed') {
            state.value = 'none'
            tripId.value = null
            lines.value = []
          }
        } else {
          applyPlantTrip(data, { keepRolling: false })
        }
        persist()
      } finally {
        loading.value = false
        refreshPromise = null
      }
    })()
    return refreshPromise
  }

  async function acquireLock() {
    if (mode.value !== 'rolling' || !tripId.value) return null
    const { data } = await http.post(`/rollings/sessions/${tripId.value}/lock`)
    applySession(data)
    persist()
    return data
  }

  async function releaseLock() {
    if (mode.value !== 'rolling' || !tripId.value) return null
    const { data } = await http.post(`/rollings/sessions/${tripId.value}/unlock`)
    applySession(data)
    persist()
    return data
  }

  async function confirmLoad(payloadLines, notes) {
    const auth = useAuthStore()
    if (mode.value === 'rolling' || rollingId.value) {
      if (!rollingId.value) throw new Error('No rolling assigned')
      // Only lock when re-editing an open LOADED session. Closed / stale ids
      // must not call /lock (backend rejects CLOSED with "Session closed").
      if (state.value === 'closed' || !tripId.value) {
        tripId.value = null
        lockUserId.value = null
        lockUserName.value = ''
      } else if (state.value === 'loaded' && tripId.value) {
        await acquireLock()
      }
      const body = {
        notes: notes || null,
        lines: payloadLines.map((l) => ({
          productId: l.productId,
          qtyLifted: l.qty,
          qtyDelivered: 0,
          qtyReturnedFull: 0,
          qtyEmpties: 0,
        })),
      }
      const { data } = await http.post(`/rollings/${rollingId.value}/sessions/load`, body)
      applySession(data, { rollingId: rollingId.value, rollingName: rollingName.value })
      cashInHand.value = 0
      emptiesInVan.value = 0
      persist()
      // Queue/next-stop already hydrated by Plant Out mount — avoid a fourth next-stop call.
      if (!nextStop.value) {
        await refreshFromServer()
      }
      return data
    }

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
    mode.value = 'legacy'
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
    let data
    if (mode.value === 'rolling') {
      ;({ data } = await http.post(`/rollings/sessions/${tripId.value}/close`, body))
    } else {
      ;({ data } = await http.post(`/plant-trips/${tripId.value}/close`, body))
    }
    state.value = 'closed'
    cashInHand.value = 0
    emptiesInVan.value = 0
    lockUserId.value = null
    lockUserName.value = ''
    // Mark returned full stock so any leftover display math is zeroed
    for (const row of lines.value) {
      const returned = (returnLines || []).find((l) => Number(l.productId) === Number(row.productId))
      row.qtyReturnedFull = returned?.qtyReturnedFull ?? Math.max(0, (row.qtyLifted || 0) - (row.qtyDelivered || 0))
      row.qtyDelivered = row.qtyLifted || 0
    }
    nextStop.value = null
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
    lockUserId.value = null
    lockUserName.value = ''
    // keep rolling assignment
    persist()
  }

  hydrateLocal()

  return {
    state,
    tripId,
    rollingId,
    rollingName,
    mode,
    lockUserId,
    lockUserName,
    lockHeldByOther,
    nextStop,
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
    acquireLock,
    releaseLock,
  }
})
