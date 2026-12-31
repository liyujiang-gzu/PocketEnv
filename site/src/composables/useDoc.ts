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

/**
 * 应用内 WebView 加载时的顶部导航隐藏：
 * URL 带 `?app=1`（应用内嵌标记）或 `?embed=1`（内置浏览器打开）时隐藏指定顶部栏，
 * 避免与 App 自带导航重复。
 */
export function isAppEmbedded(): boolean {
  return /[?&](?:app|embed)=1/.test(location.search)
}

function hideNavWhenApp(selector: string): void {
  if (isAppEmbedded()) {
    const nav = document.querySelector<HTMLElement>(selector)
    if (nav) nav.style.display = 'none'
  }
}

/** 文档页（隐私政策 / 用户服务协议）：隐藏文档顶部栏。 */
export function initAppDoc(): void {
  hideNavWhenApp('.doc-nav')
}

/** 首页（应用主页）：隐藏站点顶部栏（logo + 语言/主题切换）。 */
export function initAppHome(): void {
  hideNavWhenApp('.nav')
}
