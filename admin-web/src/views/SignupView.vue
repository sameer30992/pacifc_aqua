<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { APP_MODE_ADMIN } from '@/utils/rbac'
import { apiErrorMessage } from '@/utils/apiError'

const auth = useAuthStore()
const router = useRouter()
const name = ref('')
const phone = ref('')
const password = ref('')
const error = ref('')
const loading = ref(false)

function onPhoneInput(ev) {
  phone.value = String(ev.target.value || '')
    .replace(/\D/g, '')
    .slice(0, 10)
}

async function submit() {
  error.value = ''
  const n = name.value.trim()
  const p = phone.value.trim()
  if (!n) {
    error.value = 'Enter your full name'
    return
  }
  if (!p) {
    error.value = 'Enter your mobile number'
    return
  }
  if (p.length < 10) {
    error.value = 'Mobile number must be exactly 10 digits'
    return
  }
  if (!/^\d{10}$/.test(p)) {
    error.value = 'Mobile number can only contain digits'
    return
  }
  if (!password.value) {
    error.value = 'Enter a password'
    return
  }
  if (password.value.length < 6) {
    error.value = 'Password must be at least 6 characters'
    return
  }
  loading.value = true
  try {
    await auth.signup(n, p, password.value)
    auth.setAppMode(APP_MODE_ADMIN)
    router.push({ name: 'dashboard' })
  } catch (e) {
    error.value = apiErrorMessage(e, 'Signup failed')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="admin admin-fullscreen login-screen">
    <form class="login-card" novalidate @submit.prevent="submit">
      <div class="login-brand">
        <img class="login-brand-logo" src="/assets/brand/pacific-aqua-logo.png" alt="Pacific Aqua" width="64" height="64" />
        <h1>Create account</h1>
        <p class="muted">Sign up with mobile · starts as Accountant</p>
      </div>
      <div class="form-field">
        <label for="suName">Full name</label>
        <input id="suName" v-model="name" type="text" autocomplete="name" placeholder="Your name" />
      </div>
      <div class="form-field">
        <label for="suPhone">Mobile</label>
        <input
          id="suPhone"
          :value="phone"
          type="tel"
          inputmode="numeric"
          maxlength="10"
          autocomplete="tel"
          placeholder="10-digit mobile"
          @input="onPhoneInput"
        />
      </div>
      <div class="form-field">
        <label for="suPass">Password</label>
        <input id="suPass" v-model="password" type="password" autocomplete="new-password" placeholder="Min 6 characters" />
      </div>
      <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
      <button type="submit" class="btn btn-primary" :disabled="loading" style="width:100%">
        {{ loading ? 'Creating…' : 'Sign up' }}
      </button>
      <p class="muted login-hint">
        Already have an account?
        <router-link :to="{ name: 'login' }">Log in</router-link>
      </p>
    </form>
  </div>
</template>

<style scoped>
.login-screen {
  display: grid;
  place-items: center;
  min-height: 100vh;
  padding: 1.5rem;
  background:
    radial-gradient(1200px 600px at 10% -10%, rgba(124, 108, 240, 0.18), transparent 55%),
    radial-gradient(900px 500px at 100% 0%, rgba(11, 110, 79, 0.12), transparent 50%),
    #f4f6fb;
}
.login-card {
  width: min(420px, 100%);
  background: #fff;
  border-radius: 1rem;
  padding: 1.6rem 1.5rem 1.4rem;
  box-shadow: 0 18px 50px rgba(15, 23, 42, 0.12);
  border: 1px solid rgba(124, 108, 240, 0.12);
}
.login-brand {
  text-align: center;
  margin-bottom: 1.1rem;
}
.login-brand h1 {
  margin: 0.55rem 0 0.2rem;
  font-size: 1.35rem;
}
.login-hint {
  margin: 0.9rem 0 0;
  text-align: center;
  font-size: 0.78rem;
}
.form-field {
  margin-bottom: 0.75rem;
}
.login-hint a {
  color: var(--primary, #7c6cf0);
  font-weight: 650;
  text-decoration: none;
}
</style>
