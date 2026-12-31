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
import { onMounted, ref } from 'vue'
import LangSwitch from './LangSwitch.vue'
import { isAppEmbedded } from '../composables/useDoc'
import ThemeSwitch from './ThemeSwitch.vue'

// 官网共用顶部导航：首页/专业版/对比页高亮由 active 决定，品牌链接可指回锚点或根路径。
withDefaults(
  defineProps<{
    active?: 'home' | 'professional' | 'desktop' | 'compare'
    brandHref?: string
  }>(),
  { brandHref: '/' },
)
const root = ref<HTMLElement | null>(null)

onMounted(() => {
  if (isAppEmbedded() && root.value) root.value.style.display = 'none'
})
</script>

<template>
  <header ref="root" class="nav">
    <div class="nav-inner">
      <a class="brand" :href="brandHref">
        <img src="/logo.svg" alt="PocketEnv">
        <span class="brand-name">
          <span class="brand-name-zh">口袋环境</span>
          <span class="brand-name-sub">PocketEnv</span>
        </span>
      </a>
      <nav class="nav-links">
        <a href="/" :aria-current="active === 'home' ? 'page' : undefined" data-zh="首页" data-en="Home">首页</a>
        <a href="/professional.html" :aria-current="active === 'professional' ? 'page' : undefined" data-zh="专业版" data-en="Pro">专业版</a>
        <a href="/compare.html" :aria-current="active === 'compare' ? 'page' : undefined" data-zh="对比" data-en="Compare">对比</a>
      </nav>
      <div class="nav-actions">
        <LangSwitch />
        <ThemeSwitch />
      </div>
    </div>
  </header>
</template>
