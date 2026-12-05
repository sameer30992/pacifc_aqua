import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import http from '@/api/http'

/** Active helpers (employees) shared across Billing, Orders, P&S, Plant. */
export const useHelpersStore = defineStore('helpers', () => {
  const items = ref([])
  const loading = ref(false)
  let loadPromise = null

  const list = computed(() => items.value)

  function replaceAll(next) {
    items.value = Array.isArray(next) ? next : []
  }

  function upsert(helper) {
    if (!helper?.id) return
    const idx = items.value.findIndex((h) => String(h.id) === String(helper.id))
    if (idx >= 0) {
      const next = items.value.slice()
      next[idx] = { ...next[idx], ...helper }
      items.value = next
    } else if (helper.role === 'HELPER' || helper.role == null) {
      items.value = [...items.value, helper].sort((a, b) =>
        String(a.name || '').localeCompare(String(b.name || '')),
      )
    }
  }

  function clear() {
    items.value = []
  }

  async function fetchAll() {
    loading.value = true
    try {
      const { data } = await http.get('/employees/helpers')
      replaceAll(data || [])
      return items.value
    } finally {
      loading.value = false
    }
  }

  async function ensureLoaded({ force = false } = {}) {
    if (!force && items.value.length) return items.value
    if (loadPromise) return loadPromise
    loadPromise = fetchAll().finally(() => {
      loadPromise = null
    })
    return loadPromise
  }

  function byId(id) {
    if (id == null || id === '') return null
    return items.value.find((h) => String(h.id) === String(id)) || null
  }

  return {
    items,
    list,
    loading,
    ensureLoaded,
    fetchAll,
    upsert,
    clear,
    byId,
  }
})
