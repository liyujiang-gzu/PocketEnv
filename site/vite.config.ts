import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

/**
 * PocketEnv 官网前端构建。
 *
 * 形态：Vite 多页应用（MPA），三个 HTML 入口与部署 URL 一一对应：
 *   - index.html     → 官网首页（/）
 *   - privacy.html   → 隐私政策（/privacy.html）
 *   - agreement.html → 用户服务协议（/agreement.html）
 *
 * 约束（与 app 内 WebView 及单测保持一致，勿随意更改）：
 *   - Android 端加载 `https://pocketenv.qqtheme.cn/...` 并注入 `?theme=`、`?lang=`、
 *     `?app=1` 查询参数，页面据此切换主题/语言/隐藏导航，URL 语义必须保留。
 *   - 正文以静态 HTML 保留（SSR 式产物）：单测读仓库 `site/*.html` 断言正文，
 *     SEO 与爬虫亦读取正文，因此不把正文迁入 .vue 组件。
 *   - 图片放 `public/assets/img/`（仓库内路径 `site/public/assets/img/...`，README
 *     等引用随迁），经默认 `publicDir` 原样拷贝到 `dist/assets/img/`，HTML 用绝对
 *     路径 `/assets/img/...` 引用；构建保留原路径、不哈希，`og:image` 等绝对 URL 有效。
 */
export default defineConfig({
  plugins: [vue()],
  publicDir: 'public',
  build: {
    rollupOptions: {
      input: {
        index: 'index.html',
        privacy: 'privacy.html',
        agreement: 'agreement.html',
      },
    },
  },
})
