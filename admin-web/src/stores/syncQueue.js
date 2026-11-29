import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import http from '@/api/http'

const QUEUE_KEY = 'pa_field_visit_queue'

function loadQueue() {
  try {
    return JSON.parse(localStorage.getItem(QUEUE_KEY) || '[]')
  } catch {
    return []
  }
}

export const useSyncQueueStore = defineStore('syncQueue', () => {
  const queue = ref(loadQueue())
  const syncing = ref(false)
  const lastSyncAt = ref(null)
  const lastError = ref('')

  const pendingCount = computed(() => queue.value.length)
  const status = computed(() => {
    if (syncing.value) return 'syncing'
    if (pendingCount.value > 0) return 'pending'
    if (lastSyncAt.value) return 'done'
    return 'idle'
  })

  function persist() {
    localStorage.setItem(QUEUE_KEY, JSON.stringify(queue.value))
  }

  function enqueue(visitPayload) {
    const item = {
      clientRequestId: visitPayload.clientRequestId,
      payload: visitPayload,
      createdAt: Date.now(),
    }
    queue.value.push(item)
    persist()
  }

  async function flush() {
    if (syncing.value || !queue.value.length) return { ok: 0, fail: 0 }
    syncing.value = true
    lastError.value = ''
    let ok = 0
    let fail = 0
    const remaining = []
    for (const item of queue.value) {
      try {
        await http.post('/visits', item.payload)
        ok += 1
      } catch (e) {
        fail += 1
        lastError.value = e.response?.data?.message || 'Sync failed'
        remaining.push(item)
      }
    }
    queue.value = remaining
    persist()
    if (ok) lastSyncAt.value = Date.now()
    syncing.value = false
    return { ok, fail }
  }

  return {
    queue,
    syncing,
    pendingCount,
    status,
    lastSyncAt,
    lastError,
    enqueue,
    flush,
  }
})
