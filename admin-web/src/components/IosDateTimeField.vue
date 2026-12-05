<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import IosSelectField from '@/components/IosSelectField.vue'

const props = defineProps({
  /** ISO date-time string (Instant) */
  modelValue: { type: String, default: '' },
  ariaLabel: { type: String, default: 'Date and time' },
  placeholder: { type: String, default: 'Select date & time' },
  /** ISO or Date — calendar days before this are disabled (start of that day). */
  minDate: { type: [String, Date], default: null },
})

const emit = defineEmits(['update:modelValue', 'change'])

const open = ref(false)
const rootEl = ref(null)
const panelEl = ref(null)
const panelPos = ref({ top: 0, left: 0 })
const viewYear = ref(new Date().getFullYear())
const viewMonth = ref(new Date().getMonth())
const draftDate = ref(null) // Date | null
const hour12 = ref(12)
const minute = ref(0)
const isPm = ref(false)

const weekdays = ['S', 'M', 'T', 'W', 'T', 'F', 'S']
const monthNames = [
  'January', 'February', 'March', 'April', 'May', 'June',
  'July', 'August', 'September', 'October', 'November', 'December',
]

function pad2(n) {
  return String(n).padStart(2, '0')
}

const hourOptions = Array.from({ length: 12 }, (_, i) => ({
  value: i + 1,
  label: pad2(i + 1),
}))
const minuteOptions = Array.from({ length: 60 }, (_, i) => ({
  value: i,
  label: pad2(i),
}))

const selected = computed(() => parseIso(props.modelValue))

const displayLabel = computed(() => {
  const d = selected.value
  if (!d) return props.placeholder
  return d.toLocaleString('en-IN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
    hour12: true,
  })
})

const monthTitle = computed(
  () => `${monthNames[viewMonth.value]} ${viewYear.value}`,
)

const cells = computed(() => {
  const first = new Date(viewYear.value, viewMonth.value, 1)
  const startPad = first.getDay()
  const daysInMonth = new Date(viewYear.value, viewMonth.value + 1, 0).getDate()
  const prevDays = new Date(viewYear.value, viewMonth.value, 0).getDate()
  const list = []

  for (let i = startPad - 1; i >= 0; i -= 1) {
    const day = prevDays - i
    const date = new Date(viewYear.value, viewMonth.value - 1, day)
    list.push({ day, date, inMonth: false, key: `p-${day}` })
  }
  for (let day = 1; day <= daysInMonth; day += 1) {
    const date = new Date(viewYear.value, viewMonth.value, day)
    list.push({ day, date, inMonth: true, key: `c-${day}` })
  }
  let nextDay = 1
  while (list.length % 7 !== 0) {
    const date = new Date(viewYear.value, viewMonth.value + 1, nextDay)
    list.push({ day: nextDay, date, inMonth: false, key: `n-${nextDay}` })
    nextDay += 1
  }
  return list
})

function parseIso(value) {
  if (!value) return null
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return null
  return d
}

function sameDay(a, b) {
  return (
    a &&
    b &&
    a.getFullYear() === b.getFullYear() &&
    a.getMonth() === b.getMonth() &&
    a.getDate() === b.getDate()
  )
}

function isToday(date) {
  return sameDay(date, new Date())
}

const minDay = computed(() => {
  if (!props.minDate) return null
  const d = props.minDate instanceof Date ? props.minDate : parseIso(props.minDate)
  if (!d) return null
  return new Date(d.getFullYear(), d.getMonth(), d.getDate())
})

function isBeforeMin(date) {
  if (!minDay.value || !date) return false
  const day = new Date(date.getFullYear(), date.getMonth(), date.getDate())
  return day < minDay.value
}

function syncDraftFromValue() {
  const base = selected.value || new Date()
  draftDate.value = new Date(base.getFullYear(), base.getMonth(), base.getDate())
  viewYear.value = base.getFullYear()
  viewMonth.value = base.getMonth()
  let h = base.getHours()
  isPm.value = h >= 12
  h = h % 12
  hour12.value = h === 0 ? 12 : h
  minute.value = base.getMinutes()
}

function buildDateFromDraft() {
  const day = draftDate.value || new Date()
  let h = hour12.value % 12
  if (isPm.value) h += 12
  return new Date(day.getFullYear(), day.getMonth(), day.getDate(), h, minute.value, 0, 0)
}

function commit(date) {
  const iso = date.toISOString()
  emit('update:modelValue', iso)
  emit('change', iso)
}

function placePanel() {
  const btn = rootEl.value?.querySelector?.('.ios-date-trigger') || rootEl.value
  if (!btn) return
  const r = btn.getBoundingClientRect()
  const panelW = 300
  const gap = 8
  let left = r.left
  if (left + panelW > window.innerWidth - 8) {
    left = Math.max(8, r.right - panelW)
  }
  if (left < 8) left = 8
  let top = r.bottom + gap
  const estH = 420
  if (top + estH > window.innerHeight - 8) {
    top = Math.max(8, r.top - estH - gap)
  }
  panelPos.value = { top, left }
}

function toggle() {
  open.value = !open.value
  if (open.value) {
    syncDraftFromValue()
    placePanel()
  }
}

function close() {
  open.value = false
}

function prevMonth() {
  if (viewMonth.value === 0) {
    viewMonth.value = 11
    viewYear.value -= 1
  } else {
    viewMonth.value -= 1
  }
}

function nextMonth() {
  if (viewMonth.value === 11) {
    viewMonth.value = 0
    viewYear.value += 1
  } else {
    viewMonth.value += 1
  }
}

function pickDay(date) {
  if (isBeforeMin(date)) return
  draftDate.value = new Date(date.getFullYear(), date.getMonth(), date.getDate())
  commit(buildDateFromDraft())
}

function onTimeChange() {
  if (!draftDate.value) {
    const now = new Date()
    draftDate.value = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  }
  commit(buildDateFromDraft())
}

function onHourChange(v) {
  const n = Number(v)
  if (!Number.isFinite(n) || n < 1 || n > 12) return
  hour12.value = n
  onTimeChange()
}

function onMinuteChange(v) {
  const n = Number(v)
  if (!Number.isFinite(n) || n < 0 || n > 59) return
  minute.value = n
  onTimeChange()
}

function pickNow() {
  const now = new Date()
  draftDate.value = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  let h = now.getHours()
  isPm.value = h >= 12
  h = h % 12
  hour12.value = h === 0 ? 12 : h
  minute.value = now.getMinutes()
  commit(now)
  close()
}

function clearDate() {
  emit('update:modelValue', '')
  emit('change', '')
  close()
}

function confirmOk() {
  if (!draftDate.value) {
    const now = new Date()
    draftDate.value = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  }
  commit(buildDateFromDraft())
  close()
}

function onDocPointer(e) {
  if (!open.value) return
  const t = e.target
  if (!(t instanceof Element)) return
  if (rootEl.value?.contains(t)) return
  if (panelEl.value?.contains(t)) return
  // Nested IosSelectField panels are teleported to body
  if (t.closest('.ios-select-panel-float')) return
  close()
}

function onKey(e) {
  if (e.key === 'Escape' && open.value) close()
}

function onReposition() {
  if (!open.value) return
  placePanel()
}

watch(
  () => props.modelValue,
  () => {
    if (open.value) syncDraftFromValue()
  },
)

onMounted(() => {
  document.addEventListener('pointerdown', onDocPointer, true)
  document.addEventListener('keydown', onKey)
  window.addEventListener('resize', onReposition)
  window.addEventListener('scroll', onReposition, true)
})

onBeforeUnmount(() => {
  document.removeEventListener('pointerdown', onDocPointer, true)
  document.removeEventListener('keydown', onKey)
  window.removeEventListener('resize', onReposition)
  window.removeEventListener('scroll', onReposition, true)
})

watch(open, async (v) => {
  if (!v) return
  await nextTick()
  placePanel()
  panelEl.value?.focus?.()
})
</script>

<template>
  <div ref="rootEl" class="ios-date ios-datetime" :class="{ 'is-open': open }">
    <button
      type="button"
      class="ios-date-trigger"
      :aria-label="ariaLabel"
      :aria-expanded="open ? 'true' : 'false'"
      aria-haspopup="dialog"
      @click="toggle"
    >
      <span class="ios-date-label" :class="{ 'is-placeholder': !selected }">
        {{ displayLabel }}
      </span>
      <span class="ios-date-ico" aria-hidden="true">
        <svg viewBox="0 0 24 24" fill="none">
          <rect x="3" y="5" width="18" height="16" rx="2.5" stroke="currentColor" stroke-width="1.8" />
          <path d="M8 3v4M16 3v4M3 11h18" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" />
        </svg>
      </span>
    </button>

    <Teleport to="body">
      <div
        v-if="open"
        ref="panelEl"
        class="ios-date-panel ios-datetime-panel ios-date-panel-float"
        role="dialog"
        aria-modal="false"
        :aria-label="ariaLabel"
        tabindex="-1"
        :style="{ top: `${panelPos.top}px`, left: `${panelPos.left}px` }"
      >
        <div class="ios-date-head">
          <button type="button" class="ios-date-nav" aria-label="Previous month" @click="prevMonth">
            ‹
          </button>
          <strong>{{ monthTitle }}</strong>
          <button type="button" class="ios-date-nav" aria-label="Next month" @click="nextMonth">
            ›
          </button>
        </div>

        <div class="ios-date-week" aria-hidden="true">
          <span v-for="(w, i) in weekdays" :key="`${w}-${i}`">{{ w }}</span>
        </div>

        <div class="ios-date-grid" role="grid">
          <button
            v-for="cell in cells"
            :key="cell.key"
            type="button"
            class="ios-date-day"
            :class="{
              'is-out': !cell.inMonth,
              'is-today': isToday(cell.date),
              'is-selected': sameDay(cell.date, draftDate),
              'is-disabled': isBeforeMin(cell.date),
            }"
            :disabled="isBeforeMin(cell.date)"
            :aria-label="cell.date.toLocaleDateString('en-IN')"
            :aria-pressed="sameDay(cell.date, draftDate) ? 'true' : 'false'"
            @click="pickDay(cell.date)"
          >
            {{ cell.day }}
          </button>
        </div>

        <div class="ios-time-row" role="group" aria-label="Time">
          <span class="ios-time-label">Time</span>
          <div class="ios-time-controls">
            <IosSelectField
              class="ios-time-dd"
              :model-value="hour12"
              :options="hourOptions"
              aria-label="Hour"
              placeholder="HH"
              @change="onHourChange"
            />
            <span class="ios-time-colon" aria-hidden="true">:</span>
            <IosSelectField
              class="ios-time-dd"
              :model-value="minute"
              :options="minuteOptions"
              aria-label="Minute"
              placeholder="MM"
              @change="onMinuteChange"
            />
            <div class="ios-ampm" role="radiogroup" aria-label="AM or PM">
              <button
                type="button"
                role="radio"
                class="ios-ampm-btn"
                :class="{ 'is-active': !isPm }"
                :aria-checked="!isPm ? 'true' : 'false'"
                @click="isPm = false; onTimeChange()"
              >
                AM
              </button>
              <button
                type="button"
                role="radio"
                class="ios-ampm-btn"
                :class="{ 'is-active': isPm }"
                :aria-checked="isPm ? 'true' : 'false'"
                @click="isPm = true; onTimeChange()"
              >
                PM
              </button>
            </div>
          </div>
        </div>

        <div class="ios-date-foot ios-date-foot-split">
          <button
            type="button"
            class="ios-date-clear-btn"
            :disabled="!selected"
            @click="clearDate"
          >
            Clear
          </button>
          <div class="ios-date-foot-right">
            <button type="button" class="ios-date-today" @click="pickNow">Now</button>
            <button type="button" class="ios-date-ok" @click="confirmOk">OK</button>
          </div>
        </div>
      </div>
    </Teleport>
  </div>
</template>

<style scoped>
.ios-date {
  position: relative;
  display: inline-flex;
  vertical-align: middle;
  width: 100%;
  min-width: 0;
}

.ios-date-trigger {
  display: inline-flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.55rem;
  width: 100%;
  height: var(--control-h, 2.6rem);
  min-height: var(--control-h, 2.6rem);
  padding: 0 0.75rem 0 0.9rem;
  border-radius: var(--radius-control, 0.95rem);
  border: 1px solid rgba(255, 255, 255, 0.55);
  background:
    linear-gradient(180deg, rgba(255, 255, 255, 0.72), rgba(255, 255, 255, 0.4));
  box-shadow: var(--shadow-control,
    0 1px 2px rgba(76, 58, 160, 0.06),
    0 8px 24px rgba(76, 58, 160, 0.06),
    0 1px 0 rgba(255, 255, 255, 0.7) inset);
  -webkit-backdrop-filter: blur(16px) saturate(1.6);
  backdrop-filter: blur(16px) saturate(1.6);
  color: var(--ink, #1e1a2e);
  font: inherit;
  font-size: 0.875rem;
  font-weight: 500;
  letter-spacing: -0.01em;
  cursor: pointer;
  box-sizing: border-box;
}

.ios-date.is-open .ios-date-trigger {
  border-color: rgba(124, 108, 240, 0.45);
  box-shadow: 0 0 0 3px rgba(124, 108, 240, 0.14), var(--shadow-control,
    0 1px 2px rgba(76, 58, 160, 0.06));
}

.ios-date-label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  text-align: left;
}

.ios-date-label.is-placeholder {
  color: var(--muted, #6b6280);
}

.ios-date-ico {
  width: 1rem;
  height: 1rem;
  color: var(--muted, #6b6280);
  flex-shrink: 0;
  display: grid;
  place-items: center;
}

.ios-date-ico svg {
  width: 1rem;
  height: 1rem;
  display: block;
}

.ios-date-panel {
  position: absolute;
  top: calc(100% + 0.4rem);
  left: 0;
  z-index: 60;
  width: 18.75rem;
  padding: 0.7rem 0.7rem 0.55rem;
  border-radius: 1.25rem;
  border: 1px solid rgba(255, 255, 255, 0.7);
  background: #ffffff;
  box-shadow:
    0 22px 50px rgba(76, 58, 160, 0.18),
    0 1px 0 rgba(255, 255, 255, 0.9) inset;
  outline: none;
  animation: iosDateIn 0.2s cubic-bezier(0.22, 1, 0.36, 1);
}

.ios-date-panel-float {
  position: fixed;
  top: auto;
  left: auto;
  z-index: 1600;
}

@keyframes iosDateIn {
  from {
    opacity: 0;
    transform: translateY(6px) scale(0.96);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}

.ios-date-head {
  display: grid;
  grid-template-columns: 2rem 1fr 2rem;
  align-items: center;
  gap: 0.25rem;
  margin-bottom: 0.45rem;
}

.ios-date-head strong {
  text-align: center;
  font-size: 0.95rem;
  font-weight: 650;
  letter-spacing: -0.02em;
  color: var(--ink, #1e1a2e);
}

.ios-date-nav {
  width: 2rem;
  height: 2rem;
  border: 0;
  border-radius: 999px;
  background: rgba(124, 108, 240, 0.1);
  color: var(--primary, #7c6cf0);
  font-size: 1.15rem;
  line-height: 1;
  cursor: pointer;
  display: grid;
  place-items: center;
}

.ios-date-nav:hover {
  background: rgba(124, 108, 240, 0.18);
}

.ios-date-week,
.ios-date-grid {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  gap: 0.15rem;
}

.ios-date-week {
  margin-bottom: 0.2rem;
}

.ios-date-week span {
  text-align: center;
  font-size: 0.7rem;
  font-weight: 650;
  color: var(--muted, #6b6280);
  letter-spacing: -0.01em;
  padding: 0.2rem 0;
}

.ios-date-day {
  aspect-ratio: 1;
  border: 0;
  border-radius: 999px;
  background: transparent;
  color: var(--ink, #1e1a2e);
  font: inherit;
  font-size: 0.78rem;
  font-weight: 550;
  letter-spacing: -0.02em;
  line-height: 1;
  cursor: pointer;
  display: grid;
  place-items: center;
  transition: background 0.15s ease, color 0.15s ease, transform 0.15s ease;
}

.ios-date-day:hover {
  background: rgba(124, 108, 240, 0.1);
}

.ios-date-day.is-out {
  color: rgba(107, 98, 128, 0.4);
}

.ios-date-day.is-disabled,
.ios-date-day:disabled {
  opacity: 0.28;
  cursor: not-allowed;
  pointer-events: none;
}

.ios-date-day.is-today:not(.is-selected) {
  box-shadow: inset 0 0 0 1.5px rgba(124, 108, 240, 0.55);
  color: var(--primary, #7c6cf0);
  font-weight: 650;
}

.ios-date-day.is-selected {
  background: var(--primary, #7c6cf0);
  color: #fff;
  font-weight: 650;
  box-shadow:
    0 4px 12px rgba(124, 108, 240, 0.35),
    inset 0 0.5px 0 rgba(255, 255, 255, 0.35);
}

.ios-date-day:active {
  transform: scale(0.92);
}

.ios-time-row {
  display: flex;
  flex-direction: column;
  gap: 0.35rem;
  margin-top: 0.55rem;
  padding-top: 0.55rem;
  border-top: 1px solid rgba(124, 108, 240, 0.12);
}

.ios-time-label {
  font-size: 0.7rem;
  font-weight: 700;
  letter-spacing: 0.04em;
  text-transform: uppercase;
  color: var(--muted, #6b6280);
}

.ios-time-controls {
  display: flex;
  align-items: center;
  gap: 0.35rem;
  flex-wrap: nowrap;
  width: 100%;
}

.ios-time-dd {
  width: 5rem;
  min-width: 5rem;
  max-width: 5rem;
  flex: 0 0 5rem;
}

.ios-time-dd :deep(.ios-select-trigger) {
  height: 2.15rem;
  min-height: 2.15rem;
  max-height: 2.15rem;
  padding: 0 1.25rem 0 0.55rem;
  gap: 0;
  border-radius: 0.7rem;
  border: 1px solid rgba(124, 108, 240, 0.22);
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.95), rgba(245, 243, 255, 0.9));
  box-shadow: none;
  font-size: 0.8rem;
  font-weight: 650;
  letter-spacing: 0;
  line-height: 1;
  overflow: hidden;
}

.ios-time-dd :deep(.ios-select-label) {
  flex: 1 1 auto;
  display: block;
  min-width: 0;
  text-align: center;
  overflow: hidden;
  text-overflow: clip;
  white-space: nowrap;
  font-size: 0.8rem;
  font-weight: 650;
  line-height: 1.15;
}

.ios-time-dd :deep(.ios-select-caret) {
  width: 0.6rem;
  height: 0.6rem;
  right: 0.4rem;
}

.ios-time-dd :deep(.ios-select-caret svg) {
  width: 0.6rem;
  height: 0.4rem;
}

.ios-time-dd :deep(.ios-select-option) {
  font-size: 0.8rem;
  font-weight: 550;
  min-height: 2rem;
  padding: 0.35rem 0.7rem;
}

.ios-time-colon {
  flex: 0 0 auto;
  font-size: 0.95rem;
  font-weight: 700;
  line-height: 1;
  color: var(--muted, #6b6280);
}

.ios-ampm {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  margin-left: auto;
  height: 2.15rem;
  padding: 0.15rem;
  border-radius: 999px;
  background: rgba(124, 108, 240, 0.1);
  gap: 0.1rem;
  box-sizing: border-box;
}

.ios-ampm-btn {
  border: 0;
  background: transparent;
  color: var(--muted, #6b6280);
  font: inherit;
  font-size: 0.72rem;
  font-weight: 700;
  letter-spacing: 0.02em;
  padding: 0;
  width: 2.35rem;
  height: 1.85rem;
  border-radius: 999px;
  cursor: pointer;
  display: grid;
  place-items: center;
}

.ios-ampm-btn.is-active {
  background: var(--primary, #7c6cf0);
  color: #fff;
  box-shadow: 0 2px 8px rgba(124, 108, 240, 0.3);
}

.ios-date-foot {
  display: flex;
  justify-content: center;
  padding-top: 0.45rem;
}

.ios-date-foot-split {
  justify-content: space-between;
  align-items: center;
  gap: 0.5rem;
}

.ios-date-foot-right {
  display: inline-flex;
  align-items: center;
  gap: 0.15rem;
}

.ios-date-today,
.ios-date-clear-btn,
.ios-date-ok {
  border: 0;
  background: transparent;
  color: var(--primary, #7c6cf0);
  font: inherit;
  font-size: 0.875rem;
  font-weight: 600;
  letter-spacing: -0.015em;
  cursor: pointer;
  padding: 0.35rem 0.75rem;
  border-radius: 999px;
}

.ios-date-clear-btn {
  color: var(--muted, #6b6280);
}

.ios-date-clear-btn:disabled {
  opacity: 0.4;
  cursor: default;
}

.ios-date-ok {
  background: var(--primary, #7c6cf0);
  color: #fff;
  font-weight: 650;
  box-shadow: 0 2px 8px rgba(124, 108, 240, 0.28);
}

.ios-date-today:hover,
.ios-date-clear-btn:hover:not(:disabled) {
  background: rgba(124, 108, 240, 0.1);
  color: var(--primary, #7c6cf0);
}

.ios-date-ok:hover {
  filter: brightness(1.05);
}

</style>
