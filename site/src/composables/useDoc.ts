/**
 * 文档页（隐私政策 / 用户服务协议）行为：
 * 通过 PocketEnv 应用内 WebView 加载时（URL 带 app=1），隐藏顶部导航。
 */
export function initAppDoc(): void {
  if (/[?&]app=1/.test(location.search)) {
    const nav = document.querySelector<HTMLElement>('.doc-nav')
    if (nav) nav.style.display = 'none'
  }
}
