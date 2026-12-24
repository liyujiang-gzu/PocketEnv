import { ref } from 'vue'

export type Theme = 'light' | 'dark'

const THEME_KEY = 'pocketenv-theme'

// SSR 安全：初始值与 SSG 预渲染一致（dark），避免 hydration 不匹配；
// 客户端 initTheme() 先改 DOM 防闪屏，挂载后 restoreTheme() 同步状态。
const theme = ref<Theme>('dark')

let stopSystemListener: (() => void) | null = null

function applyDom(next: Theme): void {
  document.documentElement.setAttribute('data-theme', next)
}

function stopFollowingSystem(): void {
  stopSystemListener?.()
  stopSystemListener = null
}

/**
 * 官网配色初始化（读取 ?theme= 参数、本地偏好与系统偏好）：
 * 优先认 `?theme=light|dark`（应用内 WebView 按界面深浅追加该参数），
 * 其次本地保存的手动选择，否则跟随系统深浅并监听切换；
 * 禁用 JS 时保持 :root 的深色视觉。在入口脚本顶部同步调用，避免浅色页面先闪一帧深色。
 */
export function initTheme(): void {
  stopFollowingSystem()
  const match = /[?&]theme=(light|dark)(?:&|$)/.exec(location.search)
  if (match) {
    applyDom(match[1] as Theme)
    return
  }

  let stored: Theme | null = null
  try {
    const value = localStorage.getItem(THEME_KEY)
    if (value === 'light' || value === 'dark') stored = value
  } catch {
    // 隐私模式等场景下读取失败可忽略
  }
  if (stored) {
    applyDom(stored)
    return
  }

  if (!window.matchMedia) return
  const media = window.matchMedia('(prefers-color-scheme: light)')
  const current = (): Theme => (media.matches ? 'light' : 'dark')
  const onSystemChange = (): void => {
    const next = current()
    applyDom(next)
    theme.value = next
  }
  applyDom(current())
  media.addEventListener('change', onSystemChange)
  stopSystemListener = () => media.removeEventListener('change', onSystemChange)
}

/** 主题状态（模块级单例，跨组件共享）。 */
export function useTheme() {
  return { theme }
}

/** 切换主题：停止跟随系统、更新 DOM 与响应式状态，并持久化手动选择。 */
export function setTheme(next: Theme): void {
  stopFollowingSystem()
  theme.value = next
  applyDom(next)
  try {
    localStorage.setItem(THEME_KEY, next)
  } catch {
    // 隐私模式等场景下写入失败可忽略
  }
}

/** 客户端挂载后调用：把切换按钮状态同步为 initTheme 实际生效的主题。 */
export function restoreTheme(): void {
  const value = document.documentElement.getAttribute('data-theme')
  theme.value = value === 'light' ? 'light' : 'dark'
}
