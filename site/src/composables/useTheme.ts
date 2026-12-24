export type Theme = 'light' | 'dark'

/**
 * 官网配色初始化（读取 ?theme= 参数与系统偏好）：
 * 优先认 `?theme=light|dark`（应用内 WebView 按界面深浅追加该参数），
 * 否则跟随系统深浅并监听切换；禁用 JS 时保持 :root 的深色视觉。
 * 在入口脚本顶部同步调用，避免浅色页面先闪一帧深色。
 */
export function initTheme(): void {
  const root = document.documentElement
  const match = /[?&]theme=(light|dark)(?:&|$)/.exec(location.search)
  if (match) {
    root.setAttribute('data-theme', match[1])
    return
  }
  if (!window.matchMedia) return
  const media = window.matchMedia('(prefers-color-scheme: light)')
  const apply = (): void => {
    root.setAttribute('data-theme', media.matches ? 'light' : 'dark')
  }
  apply()
  media.addEventListener('change', apply)
}
