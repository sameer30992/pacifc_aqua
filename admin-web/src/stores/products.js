import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import http from '@/api/http'

/** Active products shared across Orders, P&S, Billing, Plant, Field. */
export const useProductsStore = defineStore('products', () => {
  const items = ref([])
  const loading = ref(false)
  let loadPromise = null

  const list = computed(() => items.value)

  function replaceAll(next) {
    items.value = Array.isArray(next) ? next : []
  }

  function clear() {
    items.value = []
  }

  async function fetchAll({ activeOnly = true } = {}) {
    loading.value = true
    try {
      const { data } = await http.get('/products', {
        params: activeOnly ? { activeOnly: true } : undefined,
      })
      replaceAll(data || [])
      return items.value
    } finally {
      loading.value = false
    }
  }

  async function ensureLoaded({ force = false, activeOnly = true } = {}) {
    if (!force && items.value.length) return items.value
    if (loadPromise) return loadPromise
    loadPromise = fetchAll({ activeOnly }).finally(() => {
      loadPromise = null
    })
    return loadPromise
  }

  function byId(id) {
    if (id == null || id === '') return null
    return items.value.find((p) => String(p.id) === String(id)) || null
  }

  return {
    items,
    list,
    loading,
    ensureLoaded,
    fetchAll,
    replaceAll,
    clear,
    byId,
  }
})
