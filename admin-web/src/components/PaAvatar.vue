<script setup>
import { computed, ref, watch } from 'vue'
import { avatarTone, customerInitials, resolvePhotoUrl } from '@/utils/avatar'

const props = defineProps({
  name: { type: String, default: '' },
  photo: { type: String, default: '' },
  size: { type: String, default: 'sm' },
  /** initials | user — user falls back to brand silhouette when no photo */
  kind: { type: String, default: 'initials' },
  /** Native tooltip; pass '' to suppress (e.g. when a hover card is used) */
  title: { type: String, default: undefined },
})

const photoBroken = ref(false)
const photoUrl = computed(() => (photoBroken.value ? '' : resolvePhotoUrl(props.photo)))
const initials = computed(() => customerInitials(props.name))
const tone = computed(() => avatarTone(props.name))
const showUserFallback = computed(() => !photoUrl.value && props.kind === 'user')

watch(
  () => props.photo,
  () => {
    photoBroken.value = false
  },
)

function onPhotoError() {
  photoBroken.value = true
}
</script>

<template>
  <span
    class="pa-avatar"
    :class="[
      `pa-av-${size}`,
      photoUrl || showUserFallback ? 'has-img' : `pa-tone-${tone}`,
      showUserFallback ? 'pa-user-fallback' : null,
    ]"
    :title="title === undefined ? name : title"
  >
    <img v-if="photoUrl" :src="photoUrl" alt="" @error="onPhotoError" />
    <img v-else-if="showUserFallback" src="/assets/brand/user-avatar.svg" alt="" />
    <template v-else>{{ initials }}</template>
  </span>
</template>
