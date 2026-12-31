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
import { isAppEmbedded } from '../composables/useDoc'

const root = ref<HTMLElement | null>(null)

onMounted(() => {
  if (isAppEmbedded() && root.value) root.value.style.display = 'none'
  const el = document.querySelector<HTMLAnchorElement>('a[data-contact]')
  if (!el) return
  const addr = `${el.dataset.user}@${el.dataset.domain}`
  el.href = `mailto:${addr}`
  el.textContent = `gzu-liyujiang (${addr})`
})
// 官网共用页脚：首页与专业版页共用同一份链接清单，避免两处漂移。
</script>

<template>
  <footer ref="root" class="footer">
    <div class="wrap">
      <div class="footer-inner">
        <div class="footer-col">
          <a class="f-brand" href="/"><img src="/logo.svg" alt="PocketEnv"><span data-zh="口袋环境（PocketEnv）" data-en="PocketEnv">口袋环境（PocketEnv）</span></a>
          <span style="color:var(--faint);font-size:0.85rem;" data-zh="手机上的全链路智能体开发环境" data-en="The full-chain agentic development environment on your phone">手机上的全链路智能体开发环境</span>
        </div>
        <div class="footer-col">
          <h5 data-zh="下载" data-en="Download">下载</h5>
          <a href="/professional.html" data-zh="专业版" data-en="Pro edition">专业版</a>
          <a href="/" data-zh="社区版" data-en="Community">社区版</a>
        </div>
        <div class="footer-col">
          <h5 data-zh="开源" data-en="Open source">开源</h5>
          <a href="https://gitee.com/li_yu_jiang/PocketEnv" target="_blank" rel="noopener" data-zh="Gitee 仓库" data-en="Gitee repo">Gitee 仓库</a>
          <a href="https://github.com/liyujiang-gzu/PocketEnv" target="_blank" rel="noopener" data-zh="GitHub 仓库" data-en="GitHub repo">GitHub 仓库</a>
        </div>
        <div class="footer-col">
          <h5 data-zh="站点" data-en="Site">站点</h5>
          <a href="/compare.html" data-zh="对比" data-en="Compare">对比</a>
        </div>
        <div class="footer-col">
          <h5 data-zh="法律" data-en="Legal">法律</h5>
          <a href="privacy.html" data-zh="隐私政策" data-en="Privacy policy">隐私政策</a>
          <a href="agreement.html" data-zh="用户服务协议" data-en="User agreement">用户服务协议</a>
        </div>
      </div>
      <div class="footer-bottom">
        <span data-zh="© 2026 · MulanPSL-2.0" data-en="© 2026 · MulanPSL-2.0">© 2026 · MulanPSL-2.0</span>
        <a href="#" data-contact data-user="1032694760" data-domain="qq.com">gzu-liyujiang</a>
      </div>
    </div>
  </footer>
</template>
