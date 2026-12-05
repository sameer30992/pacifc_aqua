<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import http from '@/api/http'
import AppConfirmDialog from '@/components/AppConfirmDialog.vue'
import PersonAvatar from '@/components/PersonAvatar.vue'
import TablePager from '@/components/TablePager.vue'
import { useAuthStore } from '@/stores/auth'
import { useHelpersStore } from '@/stores/helpers'
import { ROLE_LABELS, assignableRoles, canEditStaff, canManageRole } from '@/utils/rbac'
import { apiErrorMessage } from '@/utils/apiError'
import { MAX_IMAGE_LABEL, readImageAsDataUrl } from '@/utils/imageUpload'

const auth = useAuthStore()
const helpersStore = useHelpersStore()
const rows = ref([])
const loading = ref(false)
const total = ref(0)
const totalPages = ref(0)
const q = ref('')
const role = ref('')
const status = ref('ACTIVE')
const page = ref(0)
const pageSize = ref(25)
const pageSizeOptions = [10, 25, 50, 100]
const showForm = ref(false)
const error = ref('')
const photoPreview = ref('')
const confirmState = reactive({
  open: false,
  title: 'Confirm',
  message: '',
  confirmLabel: 'Confirm',
  danger: false,
  employee: null,
  action: null,
})
let searchTimer = null

const form = reactive({
  id: null,
  name: '',
  phone: '',
  email: '',
  role: 'HELPER',
  password: '',
  avatarPath: '',
})

const myAssignable = computed(() => (canEditStaff(auth.role) ? assignableRoles(auth.role) : []))
const showStaffActions = computed(() => canEditStaff(auth.role))

const pagerLabel = computed(() => {
  if (loading.value) return 'Loading employees…'
  if (!total.value) return 'No employees match filters'
  const from = page.value * pageSize.value + 1
  const to = Math.min((page.value + 1) * pageSize.value, total.value)
  return `Showing ${from}–${to} of ${total.value}`
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    const { data } = await http.get('/employees', {
      params: {
        q: q.value.trim() || undefined,
        role: role.value || undefined,
        status: status.value || undefined,
        page: page.value,
        size: pageSize.value,
      },
    })
    rows.value = data.content || []
    total.value = data.totalElements || 0
    totalPages.value = data.totalPages || 0
  } catch (e) {
    error.value = apiErrorMessage(e, 'Failed to load employees')
    rows.value = []
    total.value = 0
    totalPages.value = 0
  } finally {
    loading.value = false
  }
}

function applySearch() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {
    page.value = 0
    load()
  }, 280)
}

function onFilterChange() {
  page.value = 0
  load()
}

function onPageSizeChange(n) {
  if (n != null) pageSize.value = Number(n) || pageSize.value
  page.value = 0
  load()
}

function prevPage() {
  if (page.value <= 0) return
  page.value -= 1
  load()
}

function nextPage() {
  if (page.value + 1 >= totalPages.value) return
  page.value += 1
  load()
}

function openCreate() {
  const defaultRole = myAssignable.value.includes('HELPER')
    ? 'HELPER'
    : myAssignable.value[0] || 'HELPER'
  Object.assign(form, {
    id: null,
    name: '',
    phone: '',
    email: '',
    role: defaultRole,
    password: '',
    avatarPath: '',
  })
  photoPreview.value = ''
  error.value = ''
  showForm.value = true
}

function openEdit(e) {
  if (!canManageRole(auth.role, e.role)) {
    error.value = 'You cannot edit this account'
    return
  }
  Object.assign(form, {
    id: e.id,
    name: e.name,
    phone: e.phone,
    email: e.email || '',
    role: e.role,
    password: '',
    avatarPath: e.avatarPath || '',
  })
  photoPreview.value = e.avatarPath || ''
  error.value = ''
  showForm.value = true
}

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
    const dataUrl = await readImageAsDataUrl(file)
    photoPreview.value = dataUrl
    form.avatarPath = dataUrl
  } catch (err) {
    error.value = err?.message || `Image must be under ${MAX_IMAGE_LABEL}`
    photoPreview.value = ''
    form.avatarPath = ''
  } finally {
    if (input) input.value = ''
  }
}

function clearPhoto() {
  photoPreview.value = ''
  form.avatarPath = ''
}

async function save() {
  error.value = ''
  try {
    const payload = {
      name: form.name,
      phone: form.phone,
      email: form.email || null,
      role: form.role,
      password: form.password || undefined,
      avatarPath: form.avatarPath || null,
    }
    const { data } = form.id
      ? await http.put(`/employees/${form.id}`, payload)
      : await http.post('/employees', payload)
    if (data) helpersStore.upsert(data)
    else await helpersStore.fetchAll()
    showForm.value = false
    await load()
  } catch (e) {
    error.value = apiErrorMessage(e, 'Save failed')
  }
}

function askToggle(e) {
  if (!canManageRole(auth.role, e.role)) {
    error.value = 'You cannot change status for this account'
    return
  }
  const deactivating = e.status === 'ACTIVE'
  confirmState.employee = e
  confirmState.action = deactivating ? 'deactivate' : 'activate'
  confirmState.title = deactivating ? 'Deactivate employee?' : 'Activate employee?'
  confirmState.message = deactivating
    ? `Deactivate ${e.name || 'this employee'}?\nThey will not be able to sign in until activated again.`
    : `Activate ${e.name || 'this employee'}?\nThey will be able to sign in again.`
  confirmState.confirmLabel = deactivating ? 'Deactivate' : 'Activate'
  confirmState.danger = deactivating
  confirmState.open = true
}

async function confirmToggle() {
  const e = confirmState.employee
  const action = confirmState.action
  confirmState.open = false
  confirmState.employee = null
  confirmState.action = null
  if (!e || !action) return
  error.value = ''
  try {
    if (action === 'deactivate') await http.post(`/employees/${e.id}/deactivate`)
    else await http.post(`/employees/${e.id}/activate`)
    await helpersStore.fetchAll()
    await load()
  } catch (err) {
    error.value = apiErrorMessage(err, 'Status change failed')
  }
}

function label(role) {
  return ROLE_LABELS[role] || role
}

watch(q, applySearch)
onMounted(load)
</script>

<template>
  <div class="screen active has-table-pager">
    <div class="ledger-head">
      <div>
        <h2>Employees</h2>
        <p class="muted">Staff &amp; helpers · role-based access</p>
      </div>
      <button
        v-if="myAssignable.length"
        type="button"
        class="btn btn-primary"
        @click="openCreate"
      >
        ＋ Add employee
      </button>
    </div>

    <div class="toolbar">
      <input
        v-model="q"
        type="search"
        placeholder="Search name or phone…"
        @keyup.enter="page = 0; load()"
      />
      <select v-model="role" aria-label="Employee type filter" @change="onFilterChange">
        <option value="">All types</option>
        <option value="SUPERADMIN">Super admin</option>
        <option value="ADMIN">Admin</option>
        <option value="ACCOUNTANT">Accountant</option>
        <option value="HELPER">Helper</option>
      </select>
      <select v-model="status" aria-label="Status filter" @change="onFilterChange">
        <option value="ACTIVE">Active</option>
        <option value="INACTIVE">Inactive</option>
        <option value="">All</option>
      </select>
    </div>

    <div v-if="showForm" class="admin-form form-panel new-order-form">
      <div class="form-panel-head">
        <h3>{{ form.id ? 'Edit employee' : 'Add employee' }}</h3>
      </div>
      <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
      <div class="form-grid two">
        <div class="form-field">
          <label>Name <span class="req">*</span></label>
          <input v-model="form.name" type="text" placeholder="Full name" />
        </div>
        <div class="form-field">
          <label>Phone <span class="req">*</span></label>
          <input
            :value="form.phone"
            type="tel"
            inputmode="numeric"
            maxlength="10"
            placeholder="10-digit"
            @input="onPhoneInput"
          />
        </div>
        <div class="form-field">
          <label>Email <span class="muted">(optional · admin alerts)</span></label>
          <input v-model="form.email" type="email" placeholder="name@example.com" />
        </div>
        <div class="form-field">
          <label>Role <span class="req">*</span></label>
          <select v-model="form.role">
            <option v-for="r in myAssignable" :key="r" :value="r">{{ label(r) }}</option>
          </select>
        </div>
        <div class="form-field">
          <label>{{ form.id ? 'New password (optional)' : 'Password' }}</label>
          <input
            v-model="form.password"
            type="password"
            :placeholder="form.id ? 'Leave blank to keep' : 'Set password'"
          />
        </div>
      </div>
      <div class="profile-photo-field">
        <label>Profile picture</label>
        <div class="profile-photo-row">
          <div class="profile-photo-preview pa-user-fallback" :class="{ 'has-img': true }" aria-hidden="true">
            <img v-if="photoPreview" :src="photoPreview" alt="" />
            <img v-else src="/assets/brand/user-avatar.svg" alt="" />
          </div>
          <div class="profile-photo-actions">
            <p class="muted" style="margin:0 0 0.35rem">Max {{ MAX_IMAGE_LABEL }}</p>
            <input ref="empPhotoFile" type="file" accept="image/*" hidden @change="onPhotoFile" />
            <button type="button" class="btn btn-ghost btn-sm" @click="$refs.empPhotoFile.click()">Choose photo</button>
            <button v-if="photoPreview" type="button" class="btn btn-ghost btn-sm" @click="clearPhoto">Remove</button>
          </div>
        </div>
      </div>
      <div class="form-actions">
        <button type="button" class="btn btn-ghost" @click="showForm = false">Cancel</button>
        <button type="button" class="btn btn-primary" @click="save">Save employee</button>
      </div>
    </div>

    <p v-if="error && !showForm" class="form-banner-error" role="alert">{{ error }}</p>
    <p class="muted orders-hint">
      {{ loading ? 'Loading…' : pagerLabel }}
      · {{ status === 'ACTIVE' ? 'active' : status === 'INACTIVE' ? 'inactive' : 'all' }}
      · you are {{ label(auth.role) }}
    </p>
    <div class="table-wrap">
      <table class="data-table">
        <thead>
          <tr>
            <th>Name</th>
            <th>Phone</th>
            <th>Role</th>
            <th>App access</th>
            <th>Status</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="e in rows" :key="e.id">
            <td>
              <span class="person-cell">
                <PersonAvatar
                  type="employee"
                  kind="user"
                  :name="e.name"
                  :photo="e.avatarPath"
                  :phone="e.phone"
                  :email="e.email"
                  :role="e.role"
                  size="sm"
                />
                <span>{{ e.name }}</span>
              </span>
            </td>
            <td>{{ e.phone }}</td>
            <td>{{ label(e.role) }}</td>
            <td>{{ e.appAccess ? 'Yes' : 'No' }}</td>
            <td>{{ e.status }}</td>
            <td>
              <template v-if="showStaffActions && canManageRole(auth.role, e.role)">
                <button type="button" class="btn btn-ghost btn-sm" @click="openEdit(e)">Edit</button>
                <button type="button" class="btn btn-ghost btn-sm" @click="askToggle(e)">
                  {{ e.status === 'ACTIVE' ? 'Deactivate' : 'Activate' }}
                </button>
              </template>
              <span v-else-if="showStaffActions" class="muted">Protected</span>
            </td>
          </tr>
          <tr v-if="!loading && !rows.length">
            <td colspan="6">No employees</td>
          </tr>
        </tbody>
      </table>
    </div>

    <TablePager
      :label="pagerLabel"
      :page="page"
      :total-pages="totalPages"
      :page-size="pageSize"
      :page-size-options="pageSizeOptions"
      :disabled="loading"
      @prev="prevPage"
      @next="nextPage"
      @change-size="onPageSizeChange"
    />

    <AppConfirmDialog
      :open="confirmState.open"
      :title="confirmState.title"
      :message="confirmState.message"
      :confirm-label="confirmState.confirmLabel"
      cancel-label="Cancel"
      :danger="confirmState.danger"
      @confirm="confirmToggle"
      @cancel="confirmState.open = false"
    />
  </div>
</template>

<style scoped>
.profile-photo-preview {
  width: 3.1rem;
  height: 3.1rem;
  border-radius: 50%;
  overflow: hidden;
}
.profile-photo-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.customers-pager {
  margin-top: 0.55rem;
  padding: 0.55rem 0.7rem;
  border-radius: 1rem;
  border: 1px solid rgba(255, 255, 255, 0.58);
  background:
    linear-gradient(180deg, rgba(255, 255, 255, 0.94), rgba(255, 255, 255, 0.88));
  box-shadow: var(--shadow-control, 0 1px 2px rgba(76, 58, 160, 0.06));
  gap: 0.75rem;
}

.customers-pager-count {
  font-size: 0.875rem;
  font-weight: 600;
  letter-spacing: -0.01em;
  color: var(--muted, #6b6280);
}

.customers-pager-controls {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0.45rem;
  margin: 0;
  padding: 0;
  background: none;
  border: 0;
  box-shadow: none;
}

.customers-pager-size {
  display: inline-flex;
  align-items: center;
  gap: 0.4rem;
  margin: 0;
  height: var(--control-h, 2.6rem);
  color: var(--muted, #6b6280);
  font-size: 0.78rem;
  font-weight: 600;
  letter-spacing: -0.01em;
}

.customers-pager-size select {
  box-sizing: border-box;
  height: var(--control-h, 2.6rem);
  min-height: var(--control-h, 2.6rem);
  max-height: var(--control-h, 2.6rem);
  min-width: 4.25rem;
  padding: 0 1.85rem 0 0.85rem;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.62);
  background:
    linear-gradient(180deg, rgba(255, 255, 255, 0.78), rgba(237, 231, 255, 0.42));
  background-image:
    linear-gradient(180deg, rgba(255, 255, 255, 0.78), rgba(237, 231, 255, 0.42)),
    url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='12' height='8' viewBox='0 0 12 8'%3E%3Cpath fill='%237c6cf0' d='M1.2 1.4 6 6.2l4.8-4.8'/%3E%3C/svg%3E");
  background-repeat: no-repeat, no-repeat;
  background-position: 0 0, right 0.7rem center;
  background-size: auto, 0.65rem;
  box-shadow: var(--shadow-control, 0 1px 2px rgba(76, 58, 160, 0.06));
  -webkit-backdrop-filter: blur(12px) saturate(1.5);
  backdrop-filter: blur(12px) saturate(1.5);
  font: inherit;
  font-size: 0.875rem;
  font-weight: 600;
  letter-spacing: -0.015em;
  color: var(--primary, #7c6cf0);
  cursor: pointer;
  appearance: none;
  -webkit-appearance: none;
}

.customers-pager-controls .btn {
  margin: 0;
}
</style>
