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
import { onMounted } from 'vue'
import SiteFooter from '../components/SiteFooter.vue'
import SiteNav from '../components/SiteNav.vue'
import { initAppHome } from '../composables/useDoc'
import { restoreLang } from '../composables/useI18n'
import { restoreTheme } from '../composables/useTheme'

onMounted(() => {
  restoreLang()
  restoreTheme()
  initAppHome()
})
</script>

<template>
  <SiteNav active="desktop" brand-href="index.html" />
  <main class="desktop-plan">
    <h1 data-zh="规划中，敬请期待" data-en="Planned — stay tuned">规划中，敬请期待</h1>
    <p class="desktop-subtitle" data-zh="PADE（Portable Agentic Development Environment，派堤）——只管派活，固若金堤。" data-en="PADE (Portable Agentic Development Environment) — just delegate the work, solid as a golden dike.">PADE（Portable Agentic Development Environment，派堤）——只管派活，固若金堤。</p>
  </main>
  <SiteFooter />
</template>

<style scoped>
.desktop-plan {
  min-height: calc(100vh - var(--nav-h));
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  text-align: center;
  padding-top: 0;
  padding-bottom: 0;
}

.desktop-plan h1 {
  color: var(--accent);
  font-size: 1.9rem;
  margin-bottom: 12px;
}

.desktop-plan .desktop-subtitle {
  color: var(--muted);
  font-size: 0.9rem;
  max-width: 60ch;
  margin: 0;
}
</style>
