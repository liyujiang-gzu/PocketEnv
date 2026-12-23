import { ref } from 'vue'

/** 站点支持的语言。 */
export type Lang = 'zh' | 'en'

const LANG_KEY = 'pocketenv-lang'

const stored = localStorage.getItem(LANG_KEY)
const lang = ref<Lang>(stored === 'en' ? 'en' : 'zh')

/**
 * 全局语言状态（模块级单例，跨组件共享）。
 * 正文以静态 HTML 保留（SSR 式产物），切换语言时按 `data-zh` / `data-en`
 * 属性改写 DOM 文本，与既有站点的行为一致。
 */
export function useI18n() {
  return { lang }
}

/** 应用语言：改写静态正文、文档标题与 localStorage，并同步响应式状态。 */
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
      el.innerHTML = text
    } else {
      el.textContent = text
    }
  }

  const title = document.getElementById('doc-title')
  if (title?.hasAttribute('data-en')) {
    title.textContent = next === 'en' ? title.getAttribute('data-en') : title.getAttribute('data-zh')
  }

  localStorage.setItem(LANG_KEY, next)
}

export function setLang(next: Lang): void {
  applyLang(next)
}

/** 页面初始化时应用持久化的语言。 */
export function initI18n(): void {
  applyLang(lang.value)
}
