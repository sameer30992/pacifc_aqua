<script setup>
import { computed, reactive, ref } from 'vue'
import http from '@/api/http'
import PaAvatar from '@/components/PaAvatar.vue'
import { useAuthStore } from '@/stores/auth'
import { useHelpersStore } from '@/stores/helpers'
import { ROLE_LABELS } from '@/utils/rbac'
import { apiErrorMessage } from '@/utils/apiError'
import { resolvePhotoUrl } from '@/utils/avatar'
import { MAX_IMAGE_LABEL, pickCompressedPhoto, readImageAsDataUrl } from '@/utils/imageUpload'

const auth = useAuthStore()
const helpersStore = useHelpersStore()
const error = ref('')
const ok = ref('')
const saving = ref(false)
const photoPreview = ref(auth.user?.avatarPath || '')
const photoDirty = ref(false)
const photoFile = ref(null)
const photoDisplayUrl = computed(() => resolvePhotoUrl(photoPreview.value))

const form = reactive({
  name: auth.user?.name || '',
  phone: auth.user?.phone || '',
  currentPassword: '',
  newPassword: '',
  confirmPassword: '',
})

const roleLabel = computed(() => ROLE_LABELS[auth.role] || auth.role || '')

function onPhoneInput(ev) {
  form.phone = String(ev.target.value || '')
    .replace(/\D/g, '')
    .slice(0, 10)
}

async function onPhotoFile(ev) {
  const input = ev.target
  const file = input?.files?.[0]
  if (!file) return
  error.value = ''
  try {
    photoPreview.value = await readImageAsDataUrl(file)
    photoDirty.value = true
  } catch (err) {
    error.value = err?.message || `Image must be under ${MAX_IMAGE_LABEL}`
    photoPreview.value = auth.user?.avatarPath || ''
    photoDirty.value = false
  } finally {
    if (input) input.value = ''
  }
}

async function pickNativePhoto(source = 'prompt') {
  error.value = ''
  try {
    const dataUrl = await pickCompressedPhoto({ source })
    if (!dataUrl) return
    photoPreview.value = dataUrl
    photoDirty.value = true
  } catch (err) {
    error.value = err?.message || `Image must be under ${MAX_IMAGE_LABEL}`
  }
}

function clearPhoto() {
  photoPreview.value = ''
  photoDirty.value = true
  if (photoFile.value) photoFile.value.value = ''
}

async function save() {
  error.value = ''
  ok.value = ''
  const nameTrim = form.name.trim()
  const nameChanged = nameTrim !== (auth.user?.name || '')
  const phoneChanged = form.phone.trim() !== (auth.user?.phone || '')
  const passChanged = !!form.newPassword
  if (!nameChanged && !phoneChanged && !passChanged && !photoDirty.value) {
    error.value = 'Change name, photo, phone, or password'
    return
  }
  if (nameChanged && nameTrim.length < 2) {
    error.value = 'Name must be at least 2 characters'
    return
  }
  if (phoneChanged && !/^\d{10}$/.test(form.phone.trim())) {
    error.value = 'Mobile number must be exactly 10 digits'
    return
  }
  if ((phoneChanged || passChanged) && !form.currentPassword) {
    error.value = 'Enter your current password to change phone or password'
    return
  }
  if (passChanged && form.newPassword !== form.confirmPassword) {
    error.value = 'New passwords do not match'
    return
  }
  if (passChanged && form.newPassword.length < 6) {
    error.value = 'New password must be at least 6 characters'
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
    ok.value = 'Profile updated'
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not update profile')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="screen active">
    <div class="ledger-head">
      <div>
        <h2>Profile</h2>
        <p class="muted">Name, photo, mobile, or password</p>
      </div>
    </div>

    <div class="admin-form form-panel new-order-form profile-panel">
      <div class="form-panel-head">
        <h3>{{ auth.displayName }}</h3>
        <p class="muted" style="margin:0.2rem 0 0">{{ roleLabel }}</p>
      </div>
      <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
      <p v-if="ok" class="form-banner-ok" role="status">{{ ok }}</p>

      <div class="profile-photo-field">
        <label>Profile picture</label>
        <div class="profile-photo-row">
          <div class="profile-photo-preview" aria-hidden="true">
            <PaAvatar
              v-if="!photoDisplayUrl"
              :name="auth.displayName"
              kind="user"
              size="lg"
            />
            <img v-else :src="photoDisplayUrl" alt="" />
          </div>
          <div class="profile-photo-actions">
            <p class="muted" style="margin:0 0 0.35rem">Auto-compressed · max {{ MAX_IMAGE_LABEL }}</p>
            <input ref="photoFile" type="file" accept="image/*" hidden @change="onPhotoFile" />
            <button type="button" class="btn btn-ghost btn-sm" @click="pickNativePhoto('camera')">
              Camera
            </button>
            <button type="button" class="btn btn-ghost btn-sm" @click="pickNativePhoto('photos')">
              Gallery
            </button>
            <button type="button" class="btn btn-ghost btn-sm" @click="photoFile?.click()">
              Choose file
            </button>
            <button
              v-if="photoPreview"
              type="button"
              class="btn btn-ghost btn-sm"
              @click="clearPhoto"
            >
              Remove
            </button>
          </div>
        </div>
      </div>

      <div class="form-grid two">
        <div class="form-field">
          <label>Name</label>
          <input
            v-model="form.name"
            type="text"
            maxlength="120"
            autocomplete="name"
            placeholder="Your name"
          />
        </div>
        <div class="form-field">
          <label>Mobile</label>
          <input
            :value="form.phone"
            type="tel"
            inputmode="numeric"
            maxlength="10"
            autocomplete="tel"
            placeholder="10-digit mobile"
            @input="onPhoneInput"
          />
        </div>
        <div class="form-field">
          <label>Current password</label>
          <input
            v-model="form.currentPassword"
            type="password"
            autocomplete="current-password"
            placeholder="Needed for phone / password"
          />
        </div>
        <div class="form-field">
          <label>New password</label>
          <input
            v-model="form.newPassword"
            type="password"
            autocomplete="new-password"
            placeholder="Leave blank to keep"
          />
        </div>
        <div class="form-field">
          <label>Confirm new password</label>
          <input
            v-model="form.confirmPassword"
            type="password"
            autocomplete="new-password"
            placeholder="Repeat new password"
          />
        </div>
      </div>
      <div class="form-actions">
        <button type="button" class="btn btn-primary" :disabled="saving" @click="save">
          {{ saving ? 'Saving…' : 'Save changes' }}
        </button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.profile-panel {
  max-width: 40rem;
}
.form-banner-ok {
  margin: 0 0 0.75rem;
  padding: 0.55rem 0.75rem;
  border-radius: 0.65rem;
  background: rgba(11, 110, 79, 0.1);
  color: #0b6e4f;
  font-size: 0.85rem;
  font-weight: 600;
}
.profile-photo-field {
  margin-bottom: 1rem;
}
.profile-photo-row {
  display: flex;
  align-items: center;
  gap: 0.85rem;
  flex-wrap: wrap;
}
.profile-photo-preview {
  width: 4rem;
  height: 4rem;
  border-radius: 50%;
  overflow: hidden;
  display: grid;
  place-items: center;
  background: rgba(124, 108, 240, 0.08);
}
.profile-photo-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.profile-photo-actions {
  display: flex;
  gap: 0.35rem;
  flex-wrap: wrap;
}
</style>
