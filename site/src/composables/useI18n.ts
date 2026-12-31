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

import { ref } from 'vue'

/** 站点支持的语言。 */
export type Lang = 'zh' | 'en'

const LANG_KEY = 'pocketenv-lang'

// 联系方式运行时拼接，静态 HTML 不出现明文邮箱
const CONTACT_EMAIL = ['1032694760', 'qq.com'].join('@')
const fillContact = (text: string): string => text.replace(/\{email\}/g, CONTACT_EMAIL)

// SSR 安全：不在模块顶层读 localStorage（Node 无该对象）。初始 zh 与 SSG
// 预渲染的静态正文一致（避免 hydration 不匹配）；客户端挂载后由
// restoreLang() 从 localStorage 恢复用户偏好。
const lang = ref<Lang>('zh')

/**
 * 全局语言状态（模块级单例，跨组件共享）。
 * 正文为 SSG 预渲染的静态 HTML（保留 data-zh/data-en），切换语言时按
 * data-zh / data-en 属性改写 DOM 文本，与既有站点行为一致。
 */
export function useI18n() {
  return { lang }
}

/** 应用语言：改写静态正文、文档标题与 localStorage，并同步响应式状态（仅客户端）。 */
export function applyLang(next: Lang): void {
  lang.value = next
  document.documentElement.lang = next === 'en' ? 'en' : 'zh-CN'

  const nodes = document.querySelectorAll<HTMLElement>('[data-zh]')
  for (const el of nodes) {
    if (!el.hasAttribute('data-en')) continue
    const text = next === 'en' ? el.getAttribute('data-en') : el.getAttribute('data-zh')
    if (text == null) continue
    // data-html 仅用于静态作者内容里含 HTML（如 <em>）的元素；
    // 该路径走 innerHTML，严禁放置任何用户可控文本，否则会成为 XSS 注入点。
    if (el.getAttribute('data-html') === '1') {
      el.innerHTML = fillContact(text)
    } else {
      el.textContent = fillContact(text)
    }
  }

  const title = document.getElementById('doc-title')
  if (title?.hasAttribute('data-en')) {
    title.textContent = next === 'en' ? title.getAttribute('data-en') : title.getAttribute('data-zh')
  }

  try {
    localStorage.setItem(LANG_KEY, next)
  } catch {
    // 隐私模式等场景下写入失败可忽略
  }
}

export function setLang(next: Lang): void {
  applyLang(next)
}

/** 客户端挂载后调用：优先取应用注入的 `?lang=zh|en`（App 内嵌时与界面语言一致），否则 localStorage。 */
export function restoreLang(): void {
  // 应用内 WebView 按界面语言追加 ?lang=zh|en，优先于本地保存偏好
  const match = /[?&]lang=(zh|en)(?:&|$)/.exec(location.search)
  if (match) {
    applyLang(match[1] as Lang)
    return
  }
  let stored: Lang = 'zh'
  try {
    stored = localStorage.getItem(LANG_KEY) === 'en' ? 'en' : 'zh'
  } catch {
    // 忽略，回退中文
  }
  applyLang(stored)
}
