<script setup lang="ts">
import LangSwitch from './LangSwitch.vue'
import ThemeSwitch from './ThemeSwitch.vue'

// 官网共用顶部导航：首页/专业版/对比页高亮由 active 决定，品牌链接可指回锚点或根路径。
withDefaults(
  defineProps<{
    active: 'home' | 'professional' | 'compare'
    brandHref?: string
  }>(),
  { brandHref: '/' },
)
</script>

<template>
  <header class="nav">
    <div class="nav-inner">
      <a class="brand" :href="brandHref">
        <img class="logo-on-light" src="/logo/logo.svg" alt="PocketEnv">
        <img class="logo-on-dark" src="/logo/logo-inverse.svg" alt="">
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
