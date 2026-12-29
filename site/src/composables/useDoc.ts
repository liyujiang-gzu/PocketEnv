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
