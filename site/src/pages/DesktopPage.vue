<script setup lang="ts">
import { onMounted } from 'vue'
import { initAppDoc } from '../composables/useDoc'
import { restoreLang } from '../composables/useI18n'
import { restoreTheme } from '../composables/useTheme'

onMounted(() => {
  restoreLang()
  restoreTheme()
  initAppDoc()
})
</script>

<template>
  <nav class="doc-nav">
    <div class="inner">
      <a class="brand" href="index.html"><img class="logo-on-light" src="/logo/logo.svg" alt="PocketEnv"><img class="logo-on-dark" src="/logo/logo-inverse.svg" alt=""><span class="brand-name"><span class="brand-name-zh">口袋环境</span><span class="brand-name-sub">PocketEnv</span></span></a>
      <a class="back" href="index.html" data-zh="← 返回官网" data-en="← Back to site">← 返回官网</a>
    </div>
  </nav>
  <main class="desktop-plan">
    <h1 data-zh="规划中，敬请期待" data-en="Planned — stay tuned">规划中，敬请期待</h1>
    <p data-zh="便携环境（PortableEnv）正在规划中，后续进展会在官网与 App 内同步。" data-en="PortableEnv is on the roadmap. Updates will be shared on the official site and in the app.">便携环境（PortableEnv）正在规划中，后续进展会在官网与 App 内同步。</p>
  </main>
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

.desktop-plan p {
  color: var(--muted);
  margin: 0;
}
</style>
