<script setup>
import { computed } from 'vue'
import IosSelectField from '@/components/IosSelectField.vue'

const props = defineProps({
  label: { type: String, default: '' },
  page: { type: Number, default: 0 },
  totalPages: { type: Number, default: 0 },
  pageSize: { type: Number, default: 25 },
  pageSizeOptions: {
    type: Array,
    default: () => [10, 25, 50, 100],
  },
  disabled: { type: Boolean, default: false },
  sizeLabel: { type: String, default: 'Rows' },
})

const emit = defineEmits(['update:pageSize', 'prev', 'next', 'change-size'])

const sizeOptions = computed(() =>
  (props.pageSizeOptions || []).map((n) => ({
    value: n,
    label: String(n),
  })),
)

function onSizeChange(v) {
  if (props.disabled) return
  const n = Number(v)
  if (!Number.isFinite(n) || n <= 0) return
  emit('update:pageSize', n)
  emit('change-size', n)
}
</script>

<template>
  <div class="ledger-pager customers-pager table-pager">
    <span class="customers-pager-count">{{ label }}</span>
    <div class="customers-pager-controls">
      <label class="customers-pager-size">
        <span>{{ sizeLabel }}</span>
        <IosSelectField
          class="table-pager-size-select"
          :model-value="pageSize"
          :options="sizeOptions"
          aria-label="Rows per page"
          placeholder="Rows"
          @change="onSizeChange"
        />
      </label>
      <button
        type="button"
        class="btn btn-ghost btn-sm"
        :disabled="disabled || page <= 0"
        @click="emit('prev')"
      >
        ← Prev
      </button>
      <button
        type="button"
        class="btn btn-ghost btn-sm"
        :disabled="disabled || page + 1 >= totalPages"
        @click="emit('next')"
      >
        Next →
      </button>
    </div>
  </div>
</template>

<style scoped>
.ledger-pager.table-pager {
  align-items: center;
  min-height: 2.35rem;
  padding: 0.15rem 0;
  box-sizing: border-box;
}

.customers-pager-size {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  margin: 0;
  height: 2rem;
  color: var(--muted, #6b6280);
  font-size: 0.72rem;
  font-weight: 600;
  letter-spacing: -0.01em;
}

.table-pager-size-select {
  width: 4.35rem;
  min-width: 4.35rem;
  max-width: 4.6rem;
  flex: 0 0 auto;
}

.table-pager-size-select :deep(.ios-select-trigger),
.table-pager-size-select :deep(.ios-select-input) {
  height: 2rem;
  min-height: 2rem;
  max-height: 2rem;
  min-width: 0;
  width: 100%;
  padding: 0 1.2rem 0 0.5rem;
  font-size: 0.72rem;
  font-weight: 650;
  letter-spacing: 0;
  line-height: 1;
  overflow: hidden;
}

.table-pager-size-select :deep(.ios-select-label) {
  overflow: hidden;
  text-overflow: clip;
  white-space: nowrap;
  font-size: 0.72rem;
  font-weight: 650;
  line-height: 1.15;
}

.table-pager-size-select :deep(.ios-select-caret) {
  width: 0.55rem;
  height: 0.55rem;
  right: 0.35rem;
}

.table-pager-size-select :deep(.ios-select-caret svg) {
  width: 0.55rem;
  height: 0.35rem;
}
</style>
