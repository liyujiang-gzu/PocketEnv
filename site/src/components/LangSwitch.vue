<script setup lang="ts">
import { setLang, useI18n } from '../composables/useI18n'

const { lang } = useI18n()
</script>

<template>
  <div class="lang-switch" role="group" aria-label="语言">
    <button
      data-lang="zh"
      :aria-pressed="lang === 'zh' ? 'true' : 'false'"
      @click="setLang('zh')"
    >
      中
    </button>
    <button
      data-lang="en"
      :aria-pressed="lang === 'en' ? 'true' : 'false'"
      @click="setLang('en')"
    >
      EN
    </button>
  </div>
</template>
