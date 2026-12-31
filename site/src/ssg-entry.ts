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

import { createSSRApp } from 'vue'
import { renderToString } from '@vue/server-renderer'
import HomePage from './pages/HomePage.vue'
import ProfessionalPage from './pages/ProfessionalPage.vue'
import DesktopPage from './pages/DesktopPage.vue'
import PrivacyDoc from './pages/PrivacyDoc.vue'
import AgreementDoc from './pages/AgreementDoc.vue'
import ComparePage from './pages/ComparePage.vue'

export type PageName = 'home' | 'professional' | 'desktop' | 'privacy' | 'agreement' | 'compare'

const pages = {
  home: HomePage,
  professional: ProfessionalPage,
  desktop: DesktopPage,
  privacy: PrivacyDoc,
  agreement: AgreementDoc,
  compare: ComparePage,
} as const

/**
 * 构建时静态预渲染（SSG）：把页面组件渲染为静态 HTML 字符串，由 scripts/ssg.mjs
 * 注入到产物 HTML，保证部署的静态页含正文（SEO、爬虫、禁 JS 首屏、单测断言）。
 * 语言默认渲染为中文（与客户端首帧一致，避免 hydration 不匹配）。
 */
export async function renderPage(page: PageName): Promise<string> {
  const app = createSSRApp(pages[page])
  return renderToString(app)
}
