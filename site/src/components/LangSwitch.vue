/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the Mulan
 * PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */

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
      <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
        <path d="M12.87 15.07l-2.54-2.51.03-.03c1.74-1.94 2.98-4.17 3.71-6.53H17V4h-7V2H8v2H1v1.99h11.17C11.5 7.92 10.44 9.75 9 11.35 8.07 10.32 7.3 9.19 6.69 8h-2c.73 1.63 1.73 3.17 2.98 4.56l-5.09 5.02L4 19l5-5 3.11 3.11.76-2.04zM18.5 10h-2L12 22h2l1.12-3h4.75L21 22h2l-4.5-12zm-2.62 7l1.62-4.33L19.12 17h-3.24z"></path>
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
