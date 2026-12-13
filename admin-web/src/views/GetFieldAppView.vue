<script setup>
import { onMounted, ref } from 'vue'
import { fetchLatestFieldRelease } from '@/utils/fieldAppDownload'

const loading = ref(true)
const error = ref('')
const release = ref(null)

async function load() {
  loading.value = true
  error.value = ''
  try {
    release.value = await fetchLatestFieldRelease()
    if (!release.value) error.value = 'No field app build is published yet. Ask your admin.'
  } catch (e) {
    error.value = e?.message || 'Could not reach the download server'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="get-field">
    <div class="get-field-card">
      <img
        class="get-field-logo"
        src="/assets/brand/pacific-aqua-logo.png"
        alt="Pacific Aqua"
        width="72"
        height="72"
      />
      <h1>Pacific Aqua · Field</h1>
      <p class="get-field-sub">Android app for drivers &amp; helpers</p>

      <p v-if="loading" class="get-field-status">Checking latest build…</p>
      <p v-else-if="error" class="get-field-error" role="alert">{{ error }}</p>
      <template v-else-if="release">
        <p class="get-field-ver">
          Version <strong>{{ release.versionName }}</strong>
          <span>· build {{ release.versionCode }}</span>
        </p>
        <p v-if="release.releaseNotes" class="get-field-notes">{{ release.releaseNotes }}</p>
        <a class="get-field-btn" :href="release.apkUrl">Download APK</a>
        <ol class="get-field-steps">
          <li>Tap <strong>Download APK</strong>.</li>
          <li>Allow install from this browser if Android asks.</li>
          <li>Open the file → <strong>Install</strong> → sign in.</li>
        </ol>
      </template>

      <button v-if="!loading" type="button" class="get-field-refresh" @click="load">Refresh</button>
    </div>
  </div>
</template>

<style scoped>
.get-field {
  min-height: 100dvh;
  display: grid;
  place-items: center;
  padding: 1.5rem 1rem 2rem;
  background:
    radial-gradient(120% 80% at 50% -10%, rgba(124, 108, 240, 0.22), transparent 55%),
    linear-gradient(180deg, #f4f2fb 0%, #ebe7f8 100%);
  color: #1e1a2e;
  font-family: system-ui, 'Segoe UI', sans-serif;
}

.get-field-card {
  width: min(22rem, 100%);
  padding: 1.6rem 1.35rem 1.4rem;
  border-radius: 1.35rem;
  background: rgba(255, 255, 255, 0.94);
  border: 1px solid rgba(124, 108, 240, 0.18);
  box-shadow: 0 22px 50px rgba(76, 58, 158, 0.14);
  text-align: center;
}

.get-field-logo {
  display: block;
  margin: 0 auto 0.75rem;
  border-radius: 1rem;
}

.get-field-card h1 {
  margin: 0;
  font-size: 1.35rem;
  font-weight: 800;
  letter-spacing: -0.02em;
}

.get-field-sub {
  margin: 0.35rem 0 1.1rem;
  color: #6b6280;
  font-size: 0.92rem;
  font-weight: 600;
}

.get-field-ver {
  margin: 0 0 0.65rem;
  font-size: 0.95rem;
}

.get-field-ver span {
  color: #6b6280;
}

.get-field-notes {
  margin: 0 0 1rem;
  font-size: 0.86rem;
  color: #6b6280;
  line-height: 1.4;
}

.get-field-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  min-height: 3.1rem;
  margin: 0.25rem 0 1rem;
  border-radius: 0.95rem;
  background: #7c6cf0;
  color: #fff;
  font-size: 1.05rem;
  font-weight: 800;
  text-decoration: none;
  box-shadow: 0 12px 28px rgba(124, 108, 240, 0.35);
}

.get-field-btn:active {
  transform: translateY(1px);
}

.get-field-steps {
  margin: 0;
  padding: 0 0 0 1.15rem;
  text-align: left;
  font-size: 0.86rem;
  line-height: 1.5;
  color: #4b4460;
}

.get-field-status,
.get-field-error {
  margin: 0.5rem 0 1rem;
  font-size: 0.92rem;
}

.get-field-error {
  color: #be123c;
  font-weight: 650;
}

.get-field-refresh {
  margin-top: 1rem;
  border: 0;
  background: transparent;
  color: #7c6cf0;
  font-weight: 700;
  font-size: 0.88rem;
  cursor: pointer;
}
</style>
