<script setup>
import { computed, onMounted, ref } from 'vue'
import http from '@/api/http'
import { apiErrorMessage } from '@/utils/apiError'

const loading = ref(false)
const running = ref(false)
const downloading = ref('')
const error = ref('')
const ok = ref('')
const items = ref([])

const latest = computed(() => items.value[0] || null)

function formatBytes(n) {
  const bytes = Number(n) || 0
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

function formatWhen(iso) {
  if (!iso) return '—'
  try {
    return new Date(iso).toLocaleString('en-IN', {
      timeZone: 'Asia/Kolkata',
      day: '2-digit',
      month: 'short',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    })
  } catch {
    return String(iso)
  }
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const { data } = await http.get('/admin/backups')
    items.value = Array.isArray(data) ? data : []
  } catch (e) {
    error.value = apiErrorMessage(e, 'Failed to load backups')
    items.value = []
  } finally {
    loading.value = false
  }
}

async function runNow() {
  if (running.value) return
  running.value = true
  error.value = ''
  ok.value = ''
  try {
    const { data } = await http.post('/admin/backups/run')
    ok.value = data?.file?.filename
      ? `Backup created: ${data.file.filename}`
      : 'Backup created'
    await load()
  } catch (e) {
    error.value = apiErrorMessage(e, 'Backup failed')
  } finally {
    running.value = false
  }
}

async function download(filename) {
  if (!filename || downloading.value) return
  downloading.value = filename
  error.value = ''
  try {
    const { data } = await http.get(`/admin/backups/${encodeURIComponent(filename)}`, {
      responseType: 'blob',
    })
    const url = URL.createObjectURL(data)
    const a = document.createElement('a')
    a.href = url
    a.download = filename
    document.body.appendChild(a)
    a.click()
    a.remove()
    URL.revokeObjectURL(url)
  } catch (e) {
    error.value = apiErrorMessage(e, 'Download failed')
  } finally {
    downloading.value = ''
  }
}

onMounted(load)
</script>

<template>
  <div class="screen active">
    <div class="ledger-head">
      <div>
        <h2>Backups</h2>
        <p class="muted">Daily MySQL dumps · download to keep an offsite copy</p>
      </div>
      <button type="button" class="btn btn-primary" :disabled="running || loading" @click="runNow">
        {{ running ? 'Running…' : 'Run backup now' }}
      </button>
    </div>

    <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
    <p v-if="ok" class="form-banner-ok" role="status">{{ ok }}</p>

    <div class="toolbar" style="justify-content: space-between">
      <p class="muted" style="margin: 0">
        <template v-if="latest">
          Latest: <strong>{{ latest.filename }}</strong>
          · {{ formatBytes(latest.sizeBytes) }}
          · {{ formatWhen(latest.modifiedAt) }}
        </template>
        <template v-else-if="!loading">No backups yet — run one or wait for 02:00 IST</template>
        <template v-else>Loading…</template>
      </p>
      <button type="button" class="btn" :disabled="loading || running" @click="load">Refresh</button>
    </div>

    <div class="table-wrap">
      <table class="data">
        <thead>
          <tr>
            <th>File</th>
            <th>Size</th>
            <th>Created</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="!items.length && !loading">
            <td colspan="4">No backup files</td>
          </tr>
          <tr v-for="row in items" :key="row.filename">
            <td>
              <code>{{ row.filename }}</code>
            </td>
            <td>{{ formatBytes(row.sizeBytes) }}</td>
            <td>{{ formatWhen(row.modifiedAt) }}</td>
            <td class="actions">
              <button
                type="button"
                class="btn btn-sm"
                :disabled="!!downloading"
                @click="download(row.filename)"
              >
                {{ downloading === row.filename ? 'Downloading…' : 'Download' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <p class="muted" style="margin-top: 1rem">
      Automatic backup runs daily at 02:00 Asia/Kolkata. Only the latest 3 backups are kept.
      Restore instructions are in the ops docs (PROD_DB_ACCESS).
    </p>
  </div>
</template>

<style scoped>
.form-banner-ok {
  margin: 0 0 0.75rem;
  padding: 0.65rem 0.85rem;
  border-radius: 8px;
  background: #e8f6ee;
  color: #146c43;
  font-size: 0.92rem;
}
</style>
