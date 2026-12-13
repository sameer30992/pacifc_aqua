<script setup>
import { computed, ref, watch } from 'vue'

const props = defineProps({
  /** Horizontal px before dismiss. */
  threshold: { type: Number, default: 72 },
  disabled: { type: Boolean, default: false },
  /** Reset drag state when this changes (e.g. new toast). */
  resetKey: { type: [String, Number, Boolean], default: '' },
})

const emit = defineEmits(['dismiss', 'click'])

const dx = ref(0)
const dragging = ref(false)
const leaving = ref(false)

let startX = 0
let startY = 0
let tracking = false
let axis = null
let pointerId = null
let moved = false

watch(
  () => props.resetKey,
  () => {
    dx.value = 0
    dragging.value = false
    leaving.value = false
    tracking = false
    axis = null
    moved = false
  },
)

const style = computed(() => {
  const abs = Math.abs(dx.value)
  const opacity = leaving.value ? 0 : Math.max(0.2, 1 - abs / 200)
  return {
    transform: `translate3d(${dx.value}px, 0, 0)`,
    opacity: String(opacity),
    transition: dragging.value ? 'none' : 'transform 0.22s ease, opacity 0.22s ease',
    touchAction: 'pan-y',
  }
})

function onDown(e) {
  if (props.disabled || leaving.value || e.button != null && e.button !== 0) return
  pointerId = e.pointerId
  try {
    e.currentTarget.setPointerCapture(pointerId)
  } catch {
    /* ignore */
  }
  startX = e.clientX
  startY = e.clientY
  tracking = true
  axis = null
  moved = false
  dragging.value = true
}

function onMove(e) {
  if (!tracking || e.pointerId !== pointerId) return
  const mx = e.clientX - startX
  const my = e.clientY - startY
  if (!axis) {
    if (Math.abs(mx) < 8 && Math.abs(my) < 8) return
    axis = Math.abs(mx) >= Math.abs(my) ? 'x' : 'y'
    if (axis === 'y') {
      tracking = false
      dragging.value = false
      dx.value = 0
      try {
        e.currentTarget.releasePointerCapture(pointerId)
      } catch {
        /* ignore */
      }
      return
    }
  }
  if (axis !== 'x') return
  e.preventDefault()
  dx.value = mx
  if (Math.abs(mx) > 10) moved = true
}

function settle() {
  if (!dragging.value && !tracking) return
  tracking = false
  dragging.value = false
  const abs = Math.abs(dx.value)
  if (abs >= props.threshold) {
    leaving.value = true
    const dir = dx.value < 0 ? -1 : 1
    dx.value = dir * Math.max(window.innerWidth || 360, 360)
    window.setTimeout(() => {
      emit('dismiss')
      leaving.value = false
      dx.value = 0
      moved = false
      axis = null
    }, 200)
    return
  }
  dx.value = 0
  if (!moved) emit('click')
  moved = false
  axis = null
}

function onUp(e) {
  if (e.pointerId !== pointerId) return
  settle()
}

function onCancel(e) {
  if (pointerId != null && e.pointerId !== pointerId) return
  tracking = false
  dragging.value = false
  dx.value = 0
  moved = false
  axis = null
}
</script>

<template>
  <div
    class="swipe-dismiss"
    :class="{ 'is-dragging': dragging, 'is-leaving': leaving }"
    :style="style"
    @pointerdown="onDown"
    @pointermove="onMove"
    @pointerup="onUp"
    @pointercancel="onCancel"
  >
    <slot />
  </div>
</template>
