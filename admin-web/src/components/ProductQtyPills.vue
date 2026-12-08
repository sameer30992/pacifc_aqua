<script setup>
import { computed } from 'vue'
import { onProductIconError, productIcon } from '@/utils/productIcon'
import { visitProductCells } from '@/utils/visitProductCells'

const props = defineProps({
  /** Visit object with .lines, or a lines array */
  visit: { type: [Object, Array], default: null },
  lines: { type: Array, default: null },
  /** Optional catalog map/list to resolve icons */
  products: { type: [Array, Object], default: null },
  tip: { type: Boolean, default: false },
  empty: { type: String, default: '—' },
})

const cells = computed(() => {
  if (props.lines) return visitProductCells(props.lines, props.visit?.id)
  return visitProductCells(props.visit)
})

function resolveIcon(line) {
  const catalog = props.products
  if (Array.isArray(catalog)) {
    const p =
      catalog.find((x) => Number(x.id) === Number(line.productId)) ||
      catalog.find((x) => x.name?.toLowerCase() === String(line.productName || '').toLowerCase())
    if (p) return productIcon(p)
  } else if (catalog && typeof catalog === 'object') {
    const p = catalog[line.productId] || catalog[String(line.productId)]
    if (p) return productIcon(p)
  }
  return productIcon(line)
}
</script>

<template>
  <span class="order-prods product-qty-pills">
    <span
      v-for="cell in cells"
      :key="cell.key"
      class="prod-cell"
      :class="{
        'is-empty': cell.kind === 'empty',
        'prod-cell-tip': tip,
      }"
      :data-tip="tip ? cell.name : undefined"
      :title="cell.name"
      :aria-label="cell.name"
    >
      <img :src="resolveIcon(cell.line)" :alt="cell.name" @error="onProductIconError" />
      <b>{{ cell.label }}</b>
    </span>
    <span v-if="!cells.length" class="muted product-qty-pills-empty">{{ empty }}</span>
  </span>
</template>
