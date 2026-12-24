<script setup lang="ts">
import { setLang, useI18n } from '../composables/useI18n'

const { lang } = useI18n()

function toggleLang(): void {
  setLang(lang.value === 'zh' ? 'en' : 'zh')
}
</script>

<template>
  <button
    class="lang-switch"
    type="button"
    :data-lang-active="lang"
    aria-label="切换语言"
    :title="lang === 'zh' ? 'English' : '中文'"
    @click="toggleLang"
  >
    <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      <circle cx="12" cy="12" r="10"></circle>
      <path d="M2 12h20"></path>
      <path d="M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z"></path>
    </svg>
  </button>
</template>
