<script setup>
import { inject } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const router = useRouter()
const route = useRoute()
const { t } = inject('fieldUi')
const offline = route.query.offline === '1'
</script>

<template>
  <div class="screen active" style="text-align: center; padding-top: 2rem">
    <div class="app-dialog-ico is-success" style="margin: 0 auto 0.85rem" aria-hidden="true">
      <svg viewBox="0 0 24 24" width="28" height="28">
        <circle cx="12" cy="12" r="9" fill="none" stroke="currentColor" stroke-width="1.8" />
        <path d="m8.2 12.2 2.6 2.6 5-5" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" />
      </svg>
    </div>
    <h2>{{ t('successTitle') }}</h2>
    <span v-if="offline" class="badge badge-sync">{{ t('queuedSync') }}</span>
    <div class="sticky-cta" style="margin-top: 1.5rem">
      <button type="button" class="full-btn" @click="router.push({ name: 'helper-visit' })">{{ t('nextVisit') }}</button>
      <button type="button" class="ghost-full" @click="router.push({ name: 'helper-home' })">{{ t('backHome') }}</button>
    </div>
  </div>
</template>
