/*
 * Copyright (c) 2026 gzu-liyujiang (1032694760@qq.com)
 * PocketEnv is licensed under Mulan PSL v2.
 * You can use this software according to the terms and conditions of the
 * Mulan PSL v2.
 * You may obtain a copy of Mulan PSL v2 at:
 *          http://license.coscl.org.cn/MulanPSL2
 * THIS SOFTWARE IS PROVIDED ON AN "AS IS" BASIS, WITHOUT WARRANTIES OF ANY
 * KIND, EITHER EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO
 * NON-INFRINGEMENT, MERCHANTABILITY OR FIT FOR A PARTICULAR PURPOSE.
 * See the Mulan PSL v2 for more details.
 */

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

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

/**
 * PocketEnv 官网前端构建。
 *
 * 形态：Vite 多页应用（MPA），六个 HTML 入口与部署 URL 一一对应：
 *   - index.html     → 官网首页（/）
 *   - professional.html → 专业版介绍/下载引导（/professional.html）
 *   - desktop.html   → 桌面版规划页（/desktop.html）
 *   - privacy.html   → 隐私政策（/privacy.html）
 *   - agreement.html → 用户服务协议（/agreement.html）
 *   - compare.html   → 同类产品横向对比（/compare.html）
 *
 * 约束（与 app 内 WebView 及单测保持一致，勿随意更改）：
 *   - Android 端加载 `https://pocketenv.qqtheme.cn/...` 并注入 `?theme=`、`?lang=`、
 *     `?app=1` 查询参数，页面据此切换主题/语言/隐藏导航，URL 语义必须保留。
 *   - 正文由 Vue 组件（HomePage/PrivacyDoc/AgreementDoc）在构建时经
 *     `@vue/server-renderer` SSG 预渲染进产物 `<div id="app">`，保证部署静态页含正文
 *     （SEO/爬虫/禁 JS 首屏），客户端 `createSSRApp` 做 hydration 接管交互；
 *     单测断言构建产物 `site/dist/<name>.html` 的正文关键词。
 *   - 资源放 `public/{logo.svg,screens,posters}/`（仓库内路径 `site/public/...`，README
 *     等引用随迁），经默认 `publicDir` 原样拷贝到 `dist/`，
 *     HTML 用绝对路径 `/logo.svg`、`/screens/...`、`/posters/...` 引用；构建保留
 *     原路径、不哈希，`og:image` 等绝对 URL 有效。
 */
/** 移除 Vite 注入的 crossorigin 属性，避免部分 Android WebView 加载 CSS/JS 时受 CORS 模式影响。 */
function stripCrossorigin() {
  return {
    name: 'strip-crossorigin',
    transformIndexHtml: {
      order: 'post' as const,
      handler(html: string) {
        return html.replace(/ crossorigin/g, '')
      },
    },
  }
}

export default defineConfig({
  plugins: [vue(), stripCrossorigin()],
  publicDir: 'public',
  build: {
    rollupOptions: {
      input: {
        index: 'index.html',
        professional: 'professional.html',
        desktop: 'desktop.html',
        privacy: 'privacy.html',
        agreement: 'agreement.html',
        compare: 'compare.html',
      },
    },
  },
})
