<script setup lang="ts">
import { setTheme, useTheme } from '../composables/useTheme'

const { theme } = useTheme()
</script>

<template>
  <div class="theme-switch" role="group" aria-label="主题">
    <button
      data-theme-choice="dark"
      :aria-pressed="theme === 'dark' ? 'true' : 'false'"
      @click="setTheme('dark')"
    >
      暗
    </button>
    <button
      data-theme-choice="light"
      :aria-pressed="theme === 'light' ? 'true' : 'false'"
      @click="setTheme('light')"
    >
      明
    </button>
  </div>
</template>
