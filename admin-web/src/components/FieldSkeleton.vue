<script setup>
defineProps({
  /** trip | stats | visit-row | order-row | customer-row | product-line | visit-boot | queue-row | detail */
  variant: { type: String, default: 'visit-row' },
  count: { type: Number, default: 1 },
})
</script>

<template>
  <template v-if="variant === 'trip'">
    <article class="fa-skel fa-skel-trip" aria-hidden="true">
      <div class="fa-skel-trip-top">
        <div class="fa-skel-trip-title">
          <span class="fa-skel-bar fa-skel-w-40 fa-skel-h-xs" />
          <span class="fa-skel-bar fa-skel-w-55 fa-skel-h-md" />
          <div class="fa-skel-trip-meta">
            <span class="fa-skel-chip" />
            <span class="fa-skel-chip" />
          </div>
        </div>
        <span class="fa-skel-btn" />
      </div>
      <div class="fa-skel-steps">
        <span class="fa-skel-circle" />
        <span class="fa-skel-step-line" />
        <span class="fa-skel-circle" />
        <span class="fa-skel-step-line" />
        <span class="fa-skel-circle" />
      </div>
      <div class="fa-skel-van">
        <span class="fa-skel-metric" />
        <span class="fa-skel-metric" />
      </div>
    </article>
  </template>

  <template v-else-if="variant === 'stats'">
    <div class="fa-skel fa-skel-stats" aria-hidden="true">
      <div class="fa-skel-stat">
        <span class="fa-skel-bar fa-skel-w-50 fa-skel-h-xs" />
        <span class="fa-skel-bar fa-skel-w-35 fa-skel-h-lg" />
      </div>
      <div class="fa-skel-stat">
        <span class="fa-skel-bar fa-skel-w-50 fa-skel-h-xs" />
        <span class="fa-skel-bar fa-skel-w-35 fa-skel-h-lg" />
      </div>
    </div>
  </template>

  <template v-else-if="variant === 'visit-row'">
    <div
      v-for="n in count"
      :key="`vr-${n}`"
      class="fa-skel fa-skel-visit-row"
      aria-hidden="true"
    >
      <div class="fa-skel-visit-top">
        <div class="fa-skel-who">
          <span class="fa-skel-avatar" />
          <span class="fa-skel-bar fa-skel-w-55 fa-skel-h-sm" />
        </div>
        <div class="fa-skel-amt">
          <span class="fa-skel-bar fa-skel-w-40 fa-skel-h-sm" />
          <span class="fa-skel-bar fa-skel-w-50 fa-skel-h-xs" />
        </div>
      </div>
      <div class="fa-skel-pills">
        <span class="fa-skel-pill" />
        <span class="fa-skel-pill" />
        <span class="fa-skel-pill" />
      </div>
      <span class="fa-skel-bar fa-skel-w-60 fa-skel-h-xs" />
    </div>
  </template>

  <template v-else-if="variant === 'order-row'">
    <article
      v-for="n in count"
      :key="`or-${n}`"
      class="fa-skel fa-skel-order-row"
      aria-hidden="true"
    >
      <div class="fa-skel-who">
        <span class="fa-skel-avatar" />
        <div class="fa-skel-order-text">
          <span class="fa-skel-bar fa-skel-w-50 fa-skel-h-sm" />
          <span class="fa-skel-bar fa-skel-w-70 fa-skel-h-xs" />
          <span class="fa-skel-bar fa-skel-w-45 fa-skel-h-xs" />
        </div>
      </div>
      <div class="fa-skel-order-actions">
        <span class="fa-skel-btn fa-skel-btn-wide" />
        <span class="fa-skel-btn" />
      </div>
    </article>
  </template>

  <template v-else-if="variant === 'customer-row'">
    <div
      v-for="n in count"
      :key="`cr-${n}`"
      class="fa-skel fa-skel-customer-row"
      aria-hidden="true"
    >
      <span class="fa-skel-avatar" />
      <div class="fa-skel-order-text">
        <span class="fa-skel-bar fa-skel-w-55 fa-skel-h-sm" />
        <span class="fa-skel-bar fa-skel-w-40 fa-skel-h-xs" />
      </div>
      <span class="fa-skel-bar fa-skel-w-25 fa-skel-h-sm" />
    </div>
  </template>

  <template v-else-if="variant === 'product-line'">
    <div
      v-for="n in count"
      :key="`pl-${n}`"
      class="fa-skel fa-skel-product-line"
      aria-hidden="true"
    >
      <span class="fa-skel-prod-icon" />
      <div class="fa-skel-order-text">
        <span class="fa-skel-bar fa-skel-w-55 fa-skel-h-sm" />
        <span class="fa-skel-bar fa-skel-w-30 fa-skel-h-xs" />
      </div>
      <span class="fa-skel-stepper" />
      <span class="fa-skel-stepper" />
    </div>
  </template>

  <template v-else-if="variant === 'visit-boot'">
    <div class="fa-skel fa-skel-visit-boot" aria-hidden="true">
      <div class="fa-skel-customer-card">
        <span class="fa-skel-avatar fa-skel-avatar-lg" />
        <div class="fa-skel-order-text">
          <span class="fa-skel-bar fa-skel-w-55 fa-skel-h-sm" />
          <span class="fa-skel-bar fa-skel-w-45 fa-skel-h-sm" />
          <span class="fa-skel-bar fa-skel-w-60 fa-skel-h-xs" />
        </div>
      </div>
      <div class="fa-skel-products-card">
        <span class="fa-skel-bar fa-skel-w-40 fa-skel-h-xs" style="margin-bottom: 0.55rem" />
        <div
          v-for="n in 3"
          :key="`vb-${n}`"
          class="fa-skel-product-line"
        >
          <span class="fa-skel-prod-icon" />
          <div class="fa-skel-order-text">
            <span class="fa-skel-bar fa-skel-w-55 fa-skel-h-sm" />
            <span class="fa-skel-bar fa-skel-w-30 fa-skel-h-xs" />
          </div>
          <span class="fa-skel-stepper" />
          <span class="fa-skel-stepper" />
        </div>
      </div>
      <div class="fa-skel-pay-card">
        <span class="fa-skel-bar fa-skel-w-35 fa-skel-h-md" />
        <span class="fa-skel-bar fa-skel-w-100 fa-skel-h-lg" style="margin-top: 0.55rem" />
        <div class="fa-skel-pills" style="margin-top: 0.55rem">
          <span class="fa-skel-pill" />
          <span class="fa-skel-pill" />
          <span class="fa-skel-pill" />
          <span class="fa-skel-pill" />
        </div>
      </div>
    </div>
  </template>

  <template v-else-if="variant === 'queue-row'">
    <article
      v-for="n in count"
      :key="`qr-${n}`"
      class="fa-skel fa-skel-queue-row"
      aria-hidden="true"
    >
      <span class="fa-skel-avatar fa-skel-avatar-lg" />
      <div class="fa-skel-order-text" style="flex: 1">
        <span class="fa-skel-bar fa-skel-w-55 fa-skel-h-sm" />
        <span class="fa-skel-bar fa-skel-w-70 fa-skel-h-xs" />
        <div class="fa-skel-pills">
          <span class="fa-skel-pill" />
          <span class="fa-skel-pill" />
        </div>
      </div>
      <span class="fa-skel-num" />
    </article>
  </template>

  <template v-else-if="variant === 'detail'">
    <div class="fa-skel fa-skel-detail" aria-hidden="true">
      <span class="fa-skel-bar fa-skel-w-40 fa-skel-h-md" style="margin-bottom: 0.65rem" />
      <div class="fa-skel-detail-card">
        <div class="fa-skel-who">
          <span class="fa-skel-avatar" />
          <span class="fa-skel-bar fa-skel-w-50 fa-skel-h-sm" />
        </div>
        <div class="fa-skel-kpis">
          <span class="fa-skel-metric" />
          <span class="fa-skel-metric" />
          <span class="fa-skel-metric" />
        </div>
        <div class="fa-skel-pills">
          <span class="fa-skel-pill" />
          <span class="fa-skel-pill" />
        </div>
      </div>
    </div>
  </template>

  <template v-else>
    <span
      v-for="n in count"
      :key="`ln-${n}`"
      class="fa-skel-bar fa-skel-w-100 fa-skel-h-sm"
      aria-hidden="true"
    />
  </template>
</template>
