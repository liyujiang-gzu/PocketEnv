<script setup lang="ts">
import { setTheme, useTheme } from '../composables/useTheme'

const { theme } = useTheme()

function toggleTheme(): void {
  setTheme(theme.value === 'dark' ? 'light' : 'dark')
}
</script>

<template>
  <button
    class="theme-switch"
    type="button"
    :data-theme-active="theme"
    aria-label="切换主题"
    :title="theme === 'dark' ? '暗色主题' : '明亮主题'"
    @click="toggleTheme"
  >
    <svg v-if="theme === 'dark'" xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      <path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"></path>
    </svg>
    <svg v-else xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      <circle cx="12" cy="12" r="4"></circle>
      <path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M4.93 19.07l1.41-1.41M17.66 6.34l1.41-1.41"></path>
    </svg>
  </button>
</template>
