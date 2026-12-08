<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import PaAvatar from '@/components/PaAvatar.vue'
import { ROLE_LABELS } from '@/utils/rbac'

const props = defineProps({
  /** customer | employee */
  type: { type: String, default: 'customer' },
  name: { type: String, default: '' },
  photo: { type: String, default: '' },
  phone: { type: String, default: '' },
  email: { type: String, default: '' },
  address: { type: String, default: '' },
  cardNo: { type: String, default: '' },
  /** Outstanding / due for customers */
  balance: { type: [Number, String], default: null },
  role: { type: String, default: '' },
  size: { type: String, default: 'sm' },
  /** initials | user */
  kind: { type: String, default: 'initials' },
  /** vue-router location for “Open detailed view” */
  detailTo: { type: [Object, String], default: null },
  detailLabel: { type: String, default: '' },
  /** Disable hover/tap card (plain avatar) */
  disabled: { type: Boolean, default: false },
})

const emit = defineEmits(['open-detail'])

const router = useRouter()
const rootEl = ref(null)
const cardEl = ref(null)
const open = ref(false)
const pinned = ref(false)
const cardStyle = ref({ top: '0px', left: '0px' })
const instanceId = `pa-person-${Math.random().toString(36).slice(2, 9)}`
let showTimer = null
let hideTimer = null
let placeRaf = 0

const hasDetails = computed(() => {
  if (props.disabled) return false
  return !!(
    props.name ||
    props.phone ||
    props.email ||
    props.address ||
    props.cardNo ||
    props.balance != null ||
    props.role
  )
})

const roleLabel = computed(() =>
  props.role ? ROLE_LABELS[props.role] || props.role : '',
)

const balanceNum = computed(() => {
  if (props.balance == null || props.balance === '') return null
  const n = Number(props.balance)
  return Number.isFinite(n) ? n : null
})

const balanceLabel = computed(() => {
  if (balanceNum.value == null) return ''
  if (balanceNum.value < 0) return 'Advance'
  if (balanceNum.value > 0) return 'Due'
  return 'Balance'
})

const openDetailText = computed(() => {
  if (props.detailLabel) return props.detailLabel
  return props.type === 'employee' ? 'Open employee' : 'Open customer'
})

function inr(n) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(n || 0)
}

function clearTimers() {
  clearTimeout(showTimer)
  clearTimeout(hideTimer)
  showTimer = null
  hideTimer = null
}

function placeCard() {
  const el = rootEl.value
  if (!el) return
  const r = el.getBoundingClientRect()
  const cardW = Math.min(360, window.innerWidth - 16)
  // Prefer measured height; fall back to a tight estimate so we don't flip too early.
  const measured = cardEl.value?.getBoundingClientRect?.().height
  const cardH = measured && measured > 0 ? measured : 168
  const gap = 8
  const pad = 8

  let left = r.left
  if (left + cardW > window.innerWidth - pad) left = Math.max(pad, window.innerWidth - cardW - pad)
  if (left < pad) left = pad

  const spaceBelow = window.innerHeight - r.bottom - pad
  const spaceAbove = r.top - pad
  let top
  if (spaceBelow >= cardH + gap || spaceBelow >= spaceAbove) {
    top = r.bottom + gap
    if (top + cardH > window.innerHeight - pad) {
      top = Math.max(pad, window.innerHeight - cardH - pad)
    }
  } else {
    // Sit just above the avatar (bottom of card near avatar top).
    top = r.top - cardH - gap
    if (top < pad) top = pad
  }

  cardStyle.value = {
    top: `${Math.round(top)}px`,
    left: `${Math.round(left)}px`,
    width: `${cardW}px`,
  }
}

function schedulePlace() {
  cancelAnimationFrame(placeRaf)
  placeRaf = requestAnimationFrame(() => {
    placeCard()
    // Second pass after layout/fonts settle so measured height is accurate.
    placeRaf = requestAnimationFrame(() => placeCard())
  })
}

function showCard({ pin = false } = {}) {
  if (!hasDetails.value) return
  clearTimers()
  placeCard()
  open.value = true
  if (pin) pinned.value = true
  nextTick(() => schedulePlace())
  window.dispatchEvent(
    new CustomEvent('pa-person-card-open', { detail: { id: instanceId } }),
  )
}

function hideCard({ force = false } = {}) {
  if (pinned.value && !force) return
  clearTimers()
  open.value = false
  pinned.value = false
}

function onAvatarEnter() {
  if (props.disabled || !hasDetails.value) return
  if (window.matchMedia('(hover: none)').matches) return
  clearTimers()
  showTimer = setTimeout(() => showCard(), 220)
}

function onAvatarLeave() {
  if (pinned.value) return
  clearTimers()
  hideTimer = setTimeout(() => hideCard(), 180)
}

function onCardEnter() {
  clearTimers()
}

function onCardLeave() {
  if (pinned.value) return
  clearTimers()
  hideTimer = setTimeout(() => hideCard(), 160)
}

function onAvatarClick(ev) {
  if (!hasDetails.value || props.disabled) return
  ev.preventDefault()
  ev.stopPropagation()
  if (open.value && pinned.value) {
    hideCard({ force: true })
    return
  }
  showCard({ pin: true })
}

function formatPhoneDisplay(phone) {
  const raw = String(phone || '').replace(/\D/g, '')
  if (raw.length === 10) return `${raw.slice(0, 5)} ${raw.slice(5)}`
  return String(phone || '').trim()
}

function onCall(ev) {
  ev.preventDefault()
  ev.stopPropagation()
  if (!props.phone) return
  window.location.href = `tel:${String(props.phone).replace(/\D/g, '')}`
}

function onOpenDetail(ev) {
  ev.stopPropagation()
  emit('open-detail')
  if (props.detailTo) {
    router.push(props.detailTo)
  }
  hideCard({ force: true })
}

function onGlobalOpen(ev) {
  if (ev.detail?.id !== instanceId) hideCard({ force: true })
}

function onDocPointer(ev) {
  if (!open.value) return
  const t = ev.target
  if (rootEl.value?.contains(t)) return
  if (t?.closest?.(`[data-person-card="${instanceId}"]`)) return
  hideCard({ force: true })
}

function onKey(ev) {
  if (ev.key === 'Escape') hideCard({ force: true })
}

function onScrollOrResize() {
  if (open.value) schedulePlace()
}

onMounted(() => {
  window.addEventListener('pa-person-card-open', onGlobalOpen)
  document.addEventListener('pointerdown', onDocPointer, true)
  window.addEventListener('keydown', onKey)
  window.addEventListener('scroll', onScrollOrResize, true)
  window.addEventListener('resize', onScrollOrResize)
})

onBeforeUnmount(() => {
  clearTimers()
  cancelAnimationFrame(placeRaf)
  window.removeEventListener('pa-person-card-open', onGlobalOpen)
  document.removeEventListener('pointerdown', onDocPointer, true)
  window.removeEventListener('keydown', onKey)
  window.removeEventListener('scroll', onScrollOrResize, true)
  window.removeEventListener('resize', onScrollOrResize)
})

watch(
  () => [props.name, props.photo, props.phone, props.address, props.balance],
  () => {
    if (open.value) schedulePlace()
  },
)
</script>

<template>
  <span
    ref="rootEl"
    class="person-avatar"
    :class="{ 'is-open': open, 'is-interactive': hasDetails }"
    @mouseenter="onAvatarEnter"
    @mouseleave="onAvatarLeave"
    @click="onAvatarClick"
  >
    <PaAvatar :name="name" :photo="photo" :size="size" :kind="kind" title="" />

    <Teleport to="body">
      <div
        v-if="open"
        ref="cardEl"
        class="person-hover-card"
        :data-person-card="instanceId"
        :style="cardStyle"
        role="dialog"
        :aria-label="name || 'Person details'"
        @mouseenter="onCardEnter"
        @mouseleave="onCardLeave"
        @click.stop
      >
        <div class="person-hover-head">
          <PaAvatar
            class="person-hover-photo"
            :name="name"
            :photo="photo"
            :kind="kind"
            size="xl"
            title=""
          />
          <div class="person-hover-id">
            <div class="person-hover-name-row">
              <strong>{{ name || '—' }}</strong>
              <span v-if="type === 'customer' && cardNo" class="person-hover-card-pill">
                Card · {{ cardNo }}
              </span>
              <span v-else-if="type === 'employee' && roleLabel" class="person-hover-card-pill">
                {{ roleLabel }}
              </span>
            </div>
            <a
              v-if="phone"
              class="phone-call-pill person-hover-call-pill"
              :href="`tel:${String(phone).replace(/\D/g, '')}`"
              title="Call"
              aria-label="Call"
              @click="onCall"
            >
              <svg viewBox="0 0 24 24" aria-hidden="true">
                <path
                  fill="none"
                  stroke="currentColor"
                  stroke-width="1.9"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                  d="M6.6 3.8h2.3l1.1 3.2-1.5 1.5a13.2 13.2 0 0 0 5.5 5.5l1.5-1.5 3.2 1.1v2.3a1.7 1.7 0 0 1-1.7 1.7A15.2 15.2 0 0 1 4.9 5.5 1.7 1.7 0 0 1 6.6 3.8Z"
                />
              </svg>
              {{ formatPhoneDisplay(phone) }}
            </a>
            <p v-if="address" class="person-hover-line">{{ address }}</p>
            <p v-else-if="email" class="person-hover-line">{{ email }}</p>

            <div
              v-if="type === 'customer' && balanceNum != null"
              class="person-hover-due"
              :class="{ 'is-due': balanceNum > 0, 'is-credit': balanceNum < 0 }"
            >
              <span>{{ balanceLabel }}</span>
              <strong>{{ inr(Math.abs(balanceNum)) }}</strong>
            </div>
          </div>
        </div>

        <button
          v-if="detailTo"
          type="button"
          class="person-hover-footer"
          @click="onOpenDetail"
        >
          <span>{{ openDetailText }}</span>
          <span aria-hidden="true">↗</span>
        </button>
      </div>
    </Teleport>
  </span>
</template>

<style scoped>
.person-avatar {
  display: inline-flex;
  vertical-align: middle;
  line-height: 0;
}

.person-avatar.is-interactive {
  cursor: pointer;
}

.person-avatar.is-interactive :deep(.pa-avatar) {
  transition: box-shadow 0.15s ease, transform 0.15s ease;
}

.person-avatar.is-interactive:hover :deep(.pa-avatar),
.person-avatar.is-open :deep(.pa-avatar) {
  box-shadow: 0 0 0 2px #fff, 0 0 0 4px rgba(26, 115, 232, 0.45);
}
</style>

<style>
.person-hover-card {
  position: fixed;
  z-index: 12000;
  box-sizing: border-box;
  padding: 1.05rem 1.05rem 0;
  border-radius: 1.15rem;
  background: #fff;
  color: #202124;
  box-shadow:
    0 1px 2px rgba(60, 64, 67, 0.18),
    0 8px 28px rgba(60, 64, 67, 0.22);
  font-family: 'Google Sans', 'Segoe UI', system-ui, sans-serif;
  animation: person-hover-in 0.14s ease-out;
}

@keyframes person-hover-in {
  from {
    opacity: 0;
    transform: translateY(4px);
  }
  to {
    opacity: 1;
    transform: none;
  }
}

.person-hover-head {
  display: flex;
  align-items: flex-start;
  gap: 0.95rem;
  padding-bottom: 0.95rem;
}

.person-hover-photo.pa-avatar,
.person-hover-card .pa-av-xl {
  width: 4.35rem;
  height: 4.35rem;
  font-size: 1.15rem;
  box-shadow: 0 4px 14px rgba(15, 23, 42, 0.12);
}

.person-hover-id {
  min-width: 0;
  flex: 1;
  padding-top: 0.1rem;
}

.person-hover-name-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.4rem 0.5rem;
}

.person-hover-name-row strong {
  font-size: 1.18rem;
  font-weight: 700;
  line-height: 1.25;
  letter-spacing: -0.015em;
}

.person-hover-card-pill {
  display: inline-flex;
  align-items: center;
  max-width: 100%;
  padding: 0.18rem 0.55rem;
  border-radius: 999px;
  background: #eef2ff;
  color: #3730a3;
  font-size: 0.68rem;
  font-weight: 700;
  letter-spacing: 0.01em;
  line-height: 1.2;
  white-space: nowrap;
}

.person-hover-line {
  margin: 0.28rem 0 0;
  color: #5f6368;
  font-size: 0.84rem;
  line-height: 1.35;
  word-break: break-word;
}

.person-hover-call-pill {
  margin-top: 0.35rem;
}

.phone-call-pill {
  display: inline-flex;
  align-items: center;
  gap: 0.32rem;
  width: fit-content;
  max-width: 100%;
  padding: 0.32rem 0.65rem 0.32rem 0.5rem;
  border-radius: 999px;
  background: #e8f8ef;
  color: #047857;
  font-size: 0.84rem;
  font-weight: 750;
  line-height: 1.2;
  text-decoration: none;
  font-variant-numeric: tabular-nums;
}

.phone-call-pill svg {
  width: 0.95rem;
  height: 0.95rem;
  flex-shrink: 0;
}

.phone-call-pill:hover {
  background: #d7f3e3;
}

.person-hover-due {
  display: grid;
  gap: 0.1rem;
  min-width: 0;
  margin-top: 0.75rem;
  padding-top: 0.7rem;
  border-top: 1px solid #f1f3f4;
}

.person-hover-due span {
  color: #80868b;
  font-size: 0.68rem;
  font-weight: 700;
  letter-spacing: 0.04em;
  text-transform: uppercase;
}

.person-hover-due strong {
  font-size: 1.05rem;
  font-weight: 750;
  line-height: 1.2;
  color: #202124;
}

.person-hover-due.is-due strong {
  color: #c5221f;
}

.person-hover-due.is-credit strong {
  color: #137333;
}

.person-hover-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: calc(100% + 2.1rem);
  margin: 0 -1.05rem;
  padding: 0.78rem 1.05rem;
  border: 0;
  border-top: 1px solid #e8eaed;
  border-radius: 0 0 1.15rem 1.15rem;
  background: #f8f9fa;
  color: #1967d2;
  font-size: 0.88rem;
  font-weight: 600;
  cursor: pointer;
  text-align: left;
}

.person-hover-footer:hover {
  background: #f1f3f4;
}

.field-app .person-hover-card {
  font-family: inherit;
}
</style>
