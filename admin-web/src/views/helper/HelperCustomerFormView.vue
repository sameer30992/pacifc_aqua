<script setup>
import { inject, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '@/api/http'
import { apiErrorMessage } from '@/utils/apiError'

const router = useRouter()
const { t, showGlassToast } = inject('fieldUi')
const error = ref('')
const saving = ref(false)
const form = reactive({
  name: '',
  phone: '',
  cityArea: '',
  type: 'RETAIL',
})

async function save() {
  error.value = ''
  if (!form.name.trim()) {
    error.value = 'Name required'
    return
  }
  saving.value = true
  try {
    await http.post('/customers', {
      name: form.name.trim(),
      phone: form.phone.trim() || null,
      cityArea: form.cityArea.trim() || null,
      type: form.type,
    })
    showGlassToast(t('saveCustomer'))
    router.push({ name: 'helper-customers' })
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not save')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="screen active">
    <button type="button" class="back-link" @click="router.push({ name: 'helper-customers' })">← {{ t('customers') }}</button>
    <h2 class="screen-title">{{ t('customerFormTitle') }}</h2>
    <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
    <div class="form-field">
      <label>{{ t('name') }}</label>
      <input v-model="form.name" type="text" />
    </div>
    <div class="form-field">
      <label>{{ t('phone') }}</label>
      <input v-model="form.phone" type="tel" inputmode="numeric" />
    </div>
    <div class="form-field">
      <label>{{ t('city') }}</label>
      <input v-model="form.cityArea" type="text" />
    </div>
    <div class="form-field">
      <label>{{ t('type') }}</label>
      <select v-model="form.type">
        <option value="RETAIL">Retail</option>
        <option value="DEALER">Dealer</option>
        <option value="INSTITUTION">Institution</option>
      </select>
    </div>
    <div class="sticky-cta">
      <button type="button" class="full-btn" :disabled="saving" @click="save">{{ t('saveCustomer') }}</button>
    </div>
  </div>
</template>
