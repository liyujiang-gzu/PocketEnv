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
 *   - 资源放 `public/{logo,screens,posters}/`（仓库内路径 `site/public/...`，README
 *     等引用随迁），经默认 `publicDir` 原样拷贝到 `dist/{logo,screens,posters}/`，
 *     HTML 用绝对路径 `/logo/...`、`/screens/...`、`/posters/...` 引用；构建保留
 *     原路径、不哈希，`og:image` 等绝对 URL 有效。
 */
export default defineConfig({
  plugins: [vue()],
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
