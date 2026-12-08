<script setup>
import { computed, inject, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import http from '@/api/http'
import PaAvatar from '@/components/PaAvatar.vue'
import { useAuthStore } from '@/stores/auth'
import { useHelpersStore } from '@/stores/helpers'
import { apiErrorMessage } from '@/utils/apiError'
import { MAX_IMAGE_LABEL, pickCompressedPhoto } from '@/utils/imageUpload'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const helpersStore = useHelpersStore()
const { t, showGlassToast } = inject('fieldUi')

const BACK_LABEL = {
  'helper-home': 'home',
  'helper-visits': 'myVisits',
  'helper-orders': 'orders',
  'helper-more': 'more',
}

const backTarget = computed(() => {
  const from = String(route.query.from || '')
  if (BACK_LABEL[from]) return { name: from, label: t(BACK_LABEL[from]) }
  return { name: 'helper-home', label: t('home') }
})

function goBack() {
  router.push({ name: backTarget.value.name })
}

const error = ref('')
const saving = ref(false)
const photoPreview = ref(auth.user?.avatarPath || '')
const photoDirty = ref(false)
const photoBusy = ref(false)

const form = reactive({
  name: auth.user?.name || '',
  phone: auth.user?.phone || '',
  currentPassword: '',
  newPassword: '',
  confirmPassword: '',
})

function onPhoneInput(ev) {
  form.phone = String(ev.target.value || '')
    .replace(/\D/g, '')
    .slice(0, 10)
}

async function pickPhoto(source = 'prompt') {
  if (photoBusy.value) return
  error.value = ''
  photoBusy.value = true
  try {
    const dataUrl = await pickCompressedPhoto({ source })
    if (!dataUrl) return
    photoPreview.value = dataUrl
    photoDirty.value = true
  } catch (err) {
    error.value = err?.message || `Image must be under ${MAX_IMAGE_LABEL}`
  } finally {
    photoBusy.value = false
  }
}

function clearPhoto() {
  photoPreview.value = ''
  photoDirty.value = true
}

async function save() {
  error.value = ''
  const nameTrim = form.name.trim()
  const nameChanged = nameTrim !== (auth.user?.name || '')
  const phoneChanged = form.phone.trim() !== (auth.user?.phone || '')
  const passChanged = !!form.newPassword
  if (!nameChanged && !phoneChanged && !passChanged && !photoDirty.value) {
    error.value = t('profileNothingChanged')
    return
  }
  if (nameChanged && nameTrim.length < 2) {
    error.value = t('profileNameShort')
    return
  }
  if (phoneChanged && !/^\d{10}$/.test(form.phone.trim())) {
    error.value = t('profilePhoneInvalid')
    return
  }
  if ((phoneChanged || passChanged) && !form.currentPassword) {
    error.value = t('profileNeedCurrent')
    return
  }
  if (passChanged && form.newPassword !== form.confirmPassword) {
    error.value = t('profilePassMismatch')
    return
  }
  if (passChanged && form.newPassword.length < 6) {
    error.value = t('profilePassShort')
    return
  }
  saving.value = true
  try {
    const payload = {
      name: nameChanged ? nameTrim : undefined,
      currentPassword: form.currentPassword || undefined,
      phone: phoneChanged ? form.phone.trim() : undefined,
      newPassword: passChanged ? form.newPassword : undefined,
      avatarPath: photoDirty.value ? photoPreview.value || '' : undefined,
    }
    const { data } = await http.put('/auth/profile', payload)
    auth.setUser(data)
    helpersStore.upsert(data)
    form.currentPassword = ''
    form.newPassword = ''
    form.confirmPassword = ''
    form.name = data.name || ''
    form.phone = data.phone || ''
    photoPreview.value = data.avatarPath || ''
    photoDirty.value = false
    showGlassToast(t('profileSaved'))
  } catch (e) {
    error.value = apiErrorMessage(e, t('profileSaveFailed'))
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="screen active helper-profile">
    <div
      v-if="saving"
      class="helper-profile-busy"
      role="status"
      aria-live="polite"
      aria-busy="true"
    >
      <div class="helper-profile-busy-card">
        <span class="helper-profile-spinner" aria-hidden="true" />
        <span>{{ t('profileSaving') }}</span>
      </div>
    </div>

    <button type="button" class="back-link" @click="goBack">
      {{ backTarget.label }}
    </button>
    <h2 class="screen-title">{{ t('profileTitle') }}</h2>
    <p class="helper-profile-hint">{{ t('profileHint') }}</p>
    <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>

    <section class="helper-profile-card">
      <div class="helper-profile-who">
        <div class="helper-profile-photo">
          <PaAvatar
            :name="form.name || auth.user?.name"
            :photo="photoPreview"
            kind="user"
            size="lg"
          />
        </div>
        <div class="helper-profile-meta">
          <strong>{{ form.name || auth.user?.name }}</strong>
          <small>{{ auth.user?.role || 'HELPER' }}</small>
          <p class="helper-profile-photo-hint">
            {{ photoBusy ? t('profileCompressing') : `${t('profilePhotoHint')} · ${MAX_IMAGE_LABEL}` }}
          </p>
        </div>
      </div>
      <div class="helper-profile-photo-actions">
        <button
          type="button"
          class="helper-photo-btn"
          :disabled="photoBusy"
          @click="pickPhoto('camera')"
        >
          {{ t('profileTakePhoto') }}
        </button>
        <button
          type="button"
          class="helper-photo-btn"
          :disabled="photoBusy"
          @click="pickPhoto('photos')"
        >
          {{ t('profileChoosePhoto') }}
        </button>
        <button
          v-if="photoPreview"
          type="button"
          class="helper-photo-btn helper-photo-btn-danger"
          :disabled="photoBusy"
          @click="clearPhoto"
        >
          {{ t('profileRemovePhoto') }}
        </button>
      </div>
    </section>

    <section class="helper-profile-fields">
      <label class="plant-in-field">
        <span>{{ t('profileName') }}</span>
        <input
          v-model="form.name"
          type="text"
          maxlength="120"
          autocomplete="name"
          :placeholder="t('profileNamePh')"
        />
      </label>
      <label class="plant-in-field">
        <span>{{ t('profileMobile') }}</span>
        <input
          :value="form.phone"
          type="tel"
          inputmode="numeric"
          maxlength="10"
          autocomplete="tel"
          :placeholder="t('profileMobilePh')"
          @input="onPhoneInput"
        />
      </label>
      <label class="plant-in-field">
        <span>{{ t('profileCurrentPass') }}</span>
        <input
          v-model="form.currentPassword"
          type="password"
          autocomplete="current-password"
          :placeholder="t('profileCurrentPassPh')"
        />
      </label>
      <label class="plant-in-field">
        <span>{{ t('profileNewPass') }}</span>
        <input
          v-model="form.newPassword"
          type="password"
          autocomplete="new-password"
          :placeholder="t('profileNewPassPh')"
        />
      </label>
      <label class="plant-in-field">
        <span>{{ t('profileConfirmPass') }}</span>
        <input
          v-model="form.confirmPassword"
          type="password"
          autocomplete="new-password"
          :placeholder="t('profileConfirmPassPh')"
        />
      </label>
    </section>

    <div class="sticky-cta">
      <button type="button" class="full-btn" :disabled="saving" @click="save">
        {{ saving ? t('profileSaving') : t('profileSave') }}
      </button>
    </div>
  </div>
</template>
