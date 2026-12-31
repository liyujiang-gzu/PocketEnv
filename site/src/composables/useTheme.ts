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

export type Theme = 'light' | 'dark'

const THEME_KEY = 'pocketenv-theme'

// SSR 安全：初始值与 SSG 预渲染默认（浅色）一致，避免 hydration 不匹配；
// 客户端 initTheme() 先改 DOM 防闪屏，挂载后 restoreTheme() 同步状态。
const theme = ref<Theme>('light')

function applyDom(next: Theme): void {
  document.documentElement.setAttribute('data-theme', next)
}

/**
 * 官网配色初始化（读取 ?theme= 参数与本地偏好）：
 * 优先认 `?theme=light|dark`（应用内 WebView 按界面深浅追加该参数），
 * 其次本地保存的手动选择，否则默认浅色；不跟随系统深浅。
 * 在入口脚本顶部同步调用，避免页面先闪一帧其他主题。
 */
export function initTheme(): void {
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
  applyDom(stored ?? 'light')
}

/** 主题状态（模块级单例，跨组件共享）。 */
export function useTheme() {
  return { theme }
}

/** 切换主题：更新 DOM 与响应式状态，并持久化手动选择。 */
export function setTheme(next: Theme): void {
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
  theme.value = value === 'dark' ? 'dark' : 'light'
}
