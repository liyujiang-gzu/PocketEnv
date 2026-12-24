<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { setLang, useI18n } from '../composables/useI18n'

const { lang } = useI18n()

const open = ref(false)
const wrap = ref<HTMLElement | null>(null)

function choose(next: 'zh' | 'en'): void {
  setLang(next)
  open.value = false
}

function onDocumentClick(event: MouseEvent): void {
  if (wrap.value && !wrap.value.contains(event.target as Node)) open.value = false
}

onMounted(() => document.addEventListener('click', onDocumentClick))
onBeforeUnmount(() => document.removeEventListener('click', onDocumentClick))
</script>

<template>
  <div ref="wrap" class="lang-wrap" @keydown.esc="open = false">
    <button
      class="lang-switch"
      type="button"
      :data-lang-active="lang"
      aria-label="切换语言"
      aria-haspopup="menu"
      :aria-expanded="open ? 'true' : 'false'"
      aria-controls="lang-menu"
      :title="lang === 'zh' ? 'English' : '中文'"
      @click="open = !open"
    >
      <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <circle cx="12" cy="12" r="10"></circle>
        <path d="M2 12h20"></path>
        <path d="M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z"></path>
      </svg>
    </button>

    <div v-if="open" id="lang-menu" class="lang-menu" role="menu" aria-label="选择语言">
      <button
        class="lang-menu-item"
        :class="{ 'is-active': lang === 'zh' }"
        role="menuitemradio"
        :aria-checked="lang === 'zh' ? 'true' : 'false'"
        data-lang="zh"
        @click="choose('zh')"
      >
        <span>中文</span>
        <span v-if="lang === 'zh'" class="lang-menu-check" aria-hidden="true">✓</span>
      </button>
      <button
        class="lang-menu-item"
        :class="{ 'is-active': lang === 'en' }"
        role="menuitemradio"
        :aria-checked="lang === 'en' ? 'true' : 'false'"
        data-lang="en"
        @click="choose('en')"
      >
        <span>English</span>
        <span v-if="lang === 'en'" class="lang-menu-check" aria-hidden="true">✓</span>
      </button>
    </div>
  </div>
</template>
