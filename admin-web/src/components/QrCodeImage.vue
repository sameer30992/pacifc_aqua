<script setup>
import { onMounted, ref, watch } from 'vue'
import QRCode from 'qrcode'

const props = defineProps({
  value: { type: String, default: '' },
  size: { type: Number, default: 240 },
  label: { type: String, default: 'QR code' },
})

const dataUrl = ref('')
const error = ref('')

async function render() {
  error.value = ''
  dataUrl.value = ''
  const text = String(props.value || '').trim()
  if (!text) return
  try {
    dataUrl.value = await QRCode.toDataURL(text, {
      width: props.size,
      margin: 2,
      errorCorrectionLevel: 'M',
      color: { dark: '#1e1a2e', light: '#ffffff' },
    })
  } catch (e) {
    error.value = e?.message || 'Could not build QR'
  }
}

watch(() => [props.value, props.size], render)
onMounted(render)
</script>

<template>
  <div class="qr-code-image" :style="{ width: `${size}px`, height: `${size}px` }">
    <img v-if="dataUrl" :src="dataUrl" :alt="label" width="100%" height="100%" />
    <p v-else-if="error" class="qr-code-error">{{ error }}</p>
    <p v-else class="qr-code-placeholder">…</p>
  </div>
</template>

<style scoped>
.qr-code-image {
  display: grid;
  place-items: center;
  background: #fff;
  border-radius: 12px;
  overflow: hidden;
}

.qr-code-image img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.qr-code-error,
.qr-code-placeholder {
  margin: 0;
  padding: 0.75rem;
  font-size: 0.85rem;
  color: #6b6280;
  text-align: center;
}

.qr-code-error {
  color: #be123c;
}
</style>
