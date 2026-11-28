<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { apiErrorMessage } from '@/utils/apiError'

const auth = useAuthStore()
const router = useRouter()
const phoneOrEmail = ref('')
const password = ref('')
const error = ref('')
const loading = ref(false)

function onIdInput(ev) {
  const raw = String(ev.target.value || '')
  // If it looks like a mobile attempt (mostly digits), keep digits only, max 10
  const digits = raw.replace(/\D/g, '')
  const nonDigit = raw.replace(/\d/g, '').replace(/[\s+.\-()]/g, '')
  if (nonDigit.length === 0 && digits.length > 0) {
    phoneOrEmail.value = digits.slice(0, 10)
  } else {
    phoneOrEmail.value = raw
  }
}

async function submit() {
  error.value = ''
  const id = phoneOrEmail.value.trim()
  if (!id) {
    error.value = 'Enter your phone or email'
    return
  }
  if (/^\d+$/.test(id) && id.length !== 10) {
    error.value = 'Mobile number must be exactly 10 digits'
    return
  }
  if (!password.value) {
    error.value = 'Enter your password'
    return
  }
  loading.value = true
  try {
    await auth.login(id, password.value)
    router.push({ name: 'dashboard' })
  } catch (e) {
    error.value = apiErrorMessage(e, 'Invalid phone/email or password')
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
        <h1>Admin Control</h1>
        <p class="muted">Sign in to Pacific Aqua</p>
      </div>
      <div class="form-field">
        <label for="loginId">Phone or email</label>
        <input
          id="loginId"
          :value="phoneOrEmail"
          type="text"
          inputmode="email"
          autocomplete="username"
          placeholder="10-digit mobile or email"
          @input="onIdInput"
        />
      </div>
      <div class="form-field">
        <label for="loginPass">Password</label>
        <input id="loginPass" v-model="password" type="password" autocomplete="current-password" />
      </div>
      <p v-if="error" class="form-banner-error" role="alert">{{ error }}</p>
      <button type="submit" class="btn btn-primary" :disabled="loading" style="width:100%">
        {{ loading ? 'Signing in…' : 'Login' }}
      </button>
      <p class="muted login-hint">
        No account?
        <router-link :to="{ name: 'signup' }">Sign up</router-link>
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
.login-hint a {
  color: var(--primary, #7c6cf0);
  font-weight: 650;
  text-decoration: none;
}
.form-field {
  margin-bottom: 0.75rem;
}
</style>
