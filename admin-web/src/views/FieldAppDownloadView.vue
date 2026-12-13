<script setup>
import { computed, onMounted, ref } from 'vue'
import QrCodeImage from '@/components/QrCodeImage.vue'
import { fetchLatestFieldRelease, publicShareOrigin } from '@/utils/fieldAppDownload'

const loading = ref(true)
const error = ref('')
const copied = ref('')
const release = ref(null)

const shareOrigin = computed(() => publicShareOrigin())
const isLocalShare = computed(() => /localhost|127\.0\.0\.1/i.test(shareOrigin.value || ''))

async function load() {
  loading.value = true
  error.value = ''
  try {
    release.value = await fetchLatestFieldRelease()
    if (!release.value) {
      error.value = 'No field APK published yet. Publish a release first, then refresh.'
    }
  } catch (e) {
    error.value = e?.message || 'Could not load field app release'
    release.value = null
  } finally {
    loading.value = false
  }
}

async function copy(text, key) {
  if (!text) return
  try {
    await navigator.clipboard.writeText(text)
    copied.value = key
    window.setTimeout(() => {
      if (copied.value === key) copied.value = ''
    }, 1800)
  } catch {
    error.value = 'Copy failed — select the link and copy manually'
  }
}

onMounted(load)
</script>

<template>
  <div class="screen active field-app-dl">
    <div class="ledger-head">
      <div>
        <h2>Field app</h2>
        <p class="muted">Share the latest Android APK with drivers via QR or link</p>
      </div>
      <button type="button" class="btn" :disabled="loading" @click="load">
        {{ loading ? 'Loading…' : 'Refresh' }}
      </button>
    </div>

    <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
    <p v-if="isLocalShare" class="form-banner-warn" role="status">
      This browser is on a local address. Drivers need a phone-reachable URL (open Admin on the
      production server, or set <code>VITE_API_BASE</code> / <code>VITE_PUBLIC_ORIGIN</code>).
    </p>

    <div v-if="release" class="field-app-dl-grid">
      <section class="field-app-dl-card field-app-dl-qr" aria-label="QR code for drivers">
        <h3>Scan to install</h3>
        <p class="muted">Driver opens the camera / QR scanner → install page → Download APK</p>
        <QrCodeImage :value="release.landingUrl" :size="260" label="Field app download QR" />
        <p class="field-app-dl-ver">
          <strong>{{ release.versionName }}</strong>
          <span class="muted"> · build {{ release.versionCode }}</span>
        </p>
        <p v-if="release.releaseNotes" class="muted field-app-dl-notes">{{ release.releaseNotes }}</p>
      </section>

      <section class="field-app-dl-card" aria-label="Download links">
        <h3>Links</h3>
        <label class="field-app-dl-label">Install page (QR target)</label>
        <div class="field-app-dl-row">
          <input class="field-app-dl-input" type="text" readonly :value="release.landingUrl" />
          <button type="button" class="btn btn-sm" @click="copy(release.landingUrl, 'landing')">
            {{ copied === 'landing' ? 'Copied' : 'Copy' }}
          </button>
        </div>

        <label class="field-app-dl-label">Direct APK</label>
        <div class="field-app-dl-row">
          <input class="field-app-dl-input" type="text" readonly :value="release.apkUrl" />
          <button type="button" class="btn btn-sm" @click="copy(release.apkUrl, 'apk')">
            {{ copied === 'apk' ? 'Copied' : 'Copy' }}
          </button>
        </div>

        <div class="field-app-dl-actions">
          <a class="btn btn-primary" :href="release.landingUrl" target="_blank" rel="noopener">
            Open install page
          </a>
          <a class="btn" :href="release.apkUrl" target="_blank" rel="noopener">
            Download APK
          </a>
        </div>

        <ol class="field-app-dl-steps muted">
          <li>Show this QR (or WhatsApp the install page link).</li>
          <li>Driver allows <strong>Install unknown apps</strong> for Chrome / Files once.</li>
          <li>Open the APK → Install → open Pacific Aqua Field and sign in.</li>
        </ol>
      </section>
    </div>

    <p v-else-if="!loading" class="muted">No active Android release on the server.</p>
  </div>
</template>

<style scoped>
.field-app-dl-grid {
  display: grid;
  grid-template-columns: minmax(16rem, 20rem) minmax(0, 1fr);
  gap: 1.25rem;
  align-items: start;
}

@media (max-width: 820px) {
  .field-app-dl-grid {
    grid-template-columns: 1fr;
  }
}

.field-app-dl-card {
  padding: 1.15rem 1.2rem 1.25rem;
  border-radius: 14px;
  border: 1px solid rgba(124, 108, 240, 0.16);
  background: #fff;
  box-shadow: 0 10px 28px rgba(76, 58, 158, 0.06);
}

.field-app-dl-card h3 {
  margin: 0 0 0.35rem;
  font-size: 1.05rem;
}

.field-app-dl-qr {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 0.55rem;
}

.field-app-dl-qr .muted {
  margin: 0 0 0.35rem;
  font-size: 0.86rem;
}

.field-app-dl-ver {
  margin: 0.35rem 0 0;
  font-size: 0.95rem;
}

.field-app-dl-notes {
  margin: 0;
  font-size: 0.82rem;
  max-width: 16rem;
}

.field-app-dl-label {
  display: block;
  margin: 0.85rem 0 0.35rem;
  font-size: 0.78rem;
  font-weight: 700;
  color: #6b6280;
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

.field-app-dl-label:first-of-type {
  margin-top: 0.25rem;
}

.field-app-dl-row {
  display: flex;
  gap: 0.45rem;
  align-items: center;
}

.field-app-dl-input {
  flex: 1;
  min-width: 0;
  font-size: 0.86rem;
  padding: 0.55rem 0.65rem;
  border-radius: 8px;
  border: 1px solid rgba(30, 26, 46, 0.14);
  background: #f7f6fb;
}

.field-app-dl-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.55rem;
  margin-top: 1rem;
}

.field-app-dl-steps {
  margin: 1.1rem 0 0;
  padding-left: 1.15rem;
  font-size: 0.88rem;
  line-height: 1.45;
}

.form-banner-warn {
  margin: 0 0 0.85rem;
  padding: 0.65rem 0.85rem;
  border-radius: 8px;
  background: #fff7e6;
  color: #9a6700;
  font-size: 0.9rem;
}

.form-banner-warn code {
  font-size: 0.84em;
}
</style>
