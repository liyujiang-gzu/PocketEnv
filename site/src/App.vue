<script setup lang="ts">
import { onMounted } from 'vue'
import LangSwitch from './components/LangSwitch.vue'
import { initI18n } from './composables/useI18n'
import { initReveal } from './composables/useReveal'
import { initCarousel } from './composables/useCarousel'
import { initTerminal } from './composables/useTerminal'

// 首页交互壳：正文与结构保留在 index.html（SSR 式静态产物），
// Vue 只接管交互（语言切换、滚动浮现、轮播、终端回放）。
onMounted(() => {
  initI18n()
  initReveal()
  initCarousel()
  initTerminal()
})
</script>

<template>
  <Teleport to="#lang-switch-root">
    <LangSwitch />
  </Teleport>
</template>
