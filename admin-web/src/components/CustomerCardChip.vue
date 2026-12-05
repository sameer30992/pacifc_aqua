<script setup>
defineProps({
  cardNo: { type: String, default: '' },
})
</script>

<template>
  <span v-if="cardNo" class="cust-chip" :title="`Card ${cardNo}`">Card · {{ cardNo }}</span>
</template>
