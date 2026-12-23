<script setup lang="ts">
import { onMounted } from 'vue'
import { initAppDoc } from './composables/useDoc'

onMounted(initAppDoc)
</script>

<template>
  <div class="doc-shell" />
</template>
