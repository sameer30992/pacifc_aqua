<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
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
const openMenuId = ref(null)
const menuPos = ref({ top: 0, left: 0 })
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

const resetForm = reactive({
  open: false,
  employee: null,
  password: '',
  confirm: '',
})

const myAssignable = computed(() => assignableRoles(auth.role))
const showStaffActions = computed(() => canEditStaff(auth.role))

const openMenuEmployee = computed(() => {
  if (openMenuId.value == null) return null
  return rows.value.find((e) => e.id === openMenuId.value) || null
})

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

function placeMenu(event) {
  const btn = event?.currentTarget
  if (!btn) return
  const r = btn.getBoundingClientRect()
  const panelW = 168
  const panelH = 140
  let left = r.right - panelW
  if (left < 8) left = 8
  if (left + panelW > window.innerWidth - 8) left = window.innerWidth - panelW - 8
  let top = r.bottom + 6
  if (top + panelH > window.innerHeight - 8) {
    top = Math.max(8, r.top - panelH - 6)
  }
  menuPos.value = { top, left }
}

function toggleMenu(id, event) {
  event?.stopPropagation()
  if (openMenuId.value === id) {
    openMenuId.value = null
    return
  }
  placeMenu(event)
  openMenuId.value = id
}

function closeMenus() {
  openMenuId.value = null
}

function onDocPointer(e) {
  if (!openMenuId.value) return
  const t = e.target
  if (t?.closest?.('.order-menu, .order-menu-panel')) return
  closeMenus()
}

function openCreate() {
  closeMenus()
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
  closeMenus()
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
  if (!form.name?.trim()) {
    error.value = 'Enter name'
    return
  }
  if (!/^\d{10}$/.test(String(form.phone || ''))) {
    error.value = 'Enter a valid 10-digit phone'
    return
  }
  if (!form.id) {
    if (!form.password || form.password.length < 6) {
      error.value = 'Password must be at least 6 characters'
      return
    }
  } else if (form.password && form.password.length < 6) {
    error.value = 'New password must be at least 6 characters'
    return
  }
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

function openResetPassword(e) {
  closeMenus()
  if (!canManageRole(auth.role, e.role)) {
    error.value = 'You cannot reset password for this account'
    return
  }
  resetForm.open = true
  resetForm.employee = e
  resetForm.password = ''
  resetForm.confirm = ''
  error.value = ''
  showForm.value = false
}

function closeResetPassword() {
  resetForm.open = false
  resetForm.employee = null
  resetForm.password = ''
  resetForm.confirm = ''
}

async function submitResetPassword() {
  error.value = ''
  const e = resetForm.employee
  if (!e) return
  if (!resetForm.password || resetForm.password.length < 6) {
    error.value = 'Password must be at least 6 characters'
    return
  }
  if (resetForm.password !== resetForm.confirm) {
    error.value = 'Passwords do not match'
    return
  }
  try {
    await http.post(`/employees/${e.id}/reset-password`, { password: resetForm.password })
    closeResetPassword()
    error.value = ''
    await load()
  } catch (err) {
    error.value = apiErrorMessage(err, 'Password reset failed')
  }
}

function askToggle(e) {
  closeMenus()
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
onMounted(() => {
  load()
  document.addEventListener('pointerdown', onDocPointer, true)
  window.addEventListener('scroll', closeMenus, true)
  window.addEventListener('resize', closeMenus)
})
onBeforeUnmount(() => {
  document.removeEventListener('pointerdown', onDocPointer, true)
  window.removeEventListener('scroll', closeMenus, true)
  window.removeEventListener('resize', closeMenus)
})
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
          <label>
            {{ form.id ? 'New password (optional)' : 'Password' }}
            <span v-if="!form.id" class="req">*</span>
          </label>
          <input
            v-model="form.password"
            type="password"
            autocomplete="new-password"
            :placeholder="form.id ? 'Leave blank to keep current' : 'Min 6 characters'"
          />
          <p v-if="form.id" class="muted" style="margin: 0.35rem 0 0; font-size: 0.8rem">
            Admin can set a new password here — current password is not required.
          </p>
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
            <td class="order-menu-cell">
              <div v-if="showStaffActions && canManageRole(auth.role, e.role)" class="order-menu" @click.stop>
                <button
                  type="button"
                  class="order-menu-btn"
                  aria-label="Employee actions"
                  :aria-expanded="openMenuId === e.id ? 'true' : 'false'"
                  @click="toggleMenu(e.id, $event)"
                >
                  <span class="order-menu-dots" aria-hidden="true" />
                </button>
              </div>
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

    <Teleport to="body">
      <div
        v-if="openMenuEmployee"
        class="order-menu-panel order-menu-panel-float"
        role="menu"
        :style="{ top: `${menuPos.top}px`, left: `${menuPos.left}px` }"
        @click.stop
      >
        <button type="button" role="menuitem" @click="openEdit(openMenuEmployee)">
          <span class="omi omi-edit" aria-hidden="true" />
          Edit
        </button>
        <button type="button" role="menuitem" @click="openResetPassword(openMenuEmployee)">
          <span class="omi omi-key" aria-hidden="true" />
          Reset password
        </button>
        <button
          type="button"
          role="menuitem"
          :class="{ 'is-danger': openMenuEmployee.status === 'ACTIVE' }"
          @click="askToggle(openMenuEmployee)"
        >
          <span
            class="omi"
            :class="openMenuEmployee.status === 'ACTIVE' ? 'omi-cancel' : 'omi-delivered'"
            aria-hidden="true"
          />
          {{ openMenuEmployee.status === 'ACTIVE' ? 'Deactivate' : 'Activate' }}
        </button>
      </div>
    </Teleport>

    <div v-if="resetForm.open" class="admin-form form-panel new-order-form">
      <div class="form-panel-head">
        <h3>Reset password</h3>
      </div>
      <p class="muted" style="margin: 0 0 0.75rem">
        Set a new password for
        <strong>{{ resetForm.employee?.name || 'employee' }}</strong>
        ({{ resetForm.employee?.phone }}). Current password is not required.
      </p>
      <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
      <div class="form-grid two">
        <div class="form-field">
          <label>New password <span class="req">*</span></label>
          <input
            v-model="resetForm.password"
            type="password"
            autocomplete="new-password"
            placeholder="Min 6 characters"
          />
        </div>
        <div class="form-field">
          <label>Confirm password <span class="req">*</span></label>
          <input
            v-model="resetForm.confirm"
            type="password"
            autocomplete="new-password"
            placeholder="Repeat new password"
          />
        </div>
      </div>
      <div class="form-actions">
        <button type="button" class="btn btn-ghost" @click="closeResetPassword">Cancel</button>
        <button type="button" class="btn btn-primary" @click="submitResetPassword">
          Save new password
        </button>
      </div>
    </div>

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
