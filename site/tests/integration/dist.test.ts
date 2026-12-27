import test from 'node:test'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const siteRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const indexHtml = readFileSync(resolve(siteRoot, 'dist/index.html'), 'utf8')
const proHtml = readFileSync(resolve(siteRoot, 'dist/professional.html'), 'utf8')
const desktopHtml = readFileSync(resolve(siteRoot, 'dist/desktop.html'), 'utf8')
const privacyHtml = readFileSync(resolve(siteRoot, 'dist/privacy.html'), 'utf8')
const agreementHtml = readFileSync(resolve(siteRoot, 'dist/agreement.html'), 'utf8')
const compareHtml = readFileSync(resolve(siteRoot, 'dist/compare.html'), 'utf8')

function distFile(rel: string): string {
  return resolve(siteRoot, 'dist', rel)
}

function extractNavActions(html: string): string {
  const start = html.indexOf('<div class="nav-actions">')
  assert.notEqual(start, -1, 'dist/index.html 缺少 .nav-actions')
  const end = html.indexOf('</header>', start)
  assert.notEqual(end, -1, 'dist/index.html 导航缺少闭合标签')
  return html.slice(start, end)
}

void test('各 HTML 入口禁用浏览器缓存', () => {
  for (const html of [indexHtml, proHtml, desktopHtml, privacyHtml, agreementHtml, compareHtml]) {
    assert.match(html, /<meta http-equiv="Cache-Control" content="no-cache, no-store, must-revalidate">/)
    assert.match(html, /<meta http-equiv="Pragma" content="no-cache">/)
    assert.match(html, /<meta http-equiv="Expires" content="0">/)
  }
})

void test('首页顶部导航操作区由语言与主题偏好切换构成', () => {
  const nav = extractNavActions(indexHtml)

  assert.match(nav, /class="lang-switch"/)
  assert.match(nav, /class="theme-switch"/)
  assert.doesNotMatch(nav, /<a\b/)
  const groups = nav.match(/class="(?:lang-switch|theme-switch)"/g) ?? []
  assert.equal(groups.length, 2)

  const langButton = nav.match(/<button[^>]*data-lang-active="zh"[^>]*>/)
  const themeButton = nav.match(/<button[^>]*data-theme-active="dark"[^>]*>/)
  assert.ok(langButton, '缺少语言切换按钮')
  assert.ok(themeButton, '缺少主题切换按钮')
  assert.match(langButton[0], /aria-label="切换语言"/)
  assert.match(themeButton[0], /aria-label="切换主题"/)
  assert.match(nav, /<svg/)
})

void test('首页默认渲染中文产品介绍与下载入口', () => {
  assert.match(indexHtml, /Gitee 下载/)
  assert.match(indexHtml, /Github 下载/)
  assert.match(indexHtml, /手机上<em>完整的智能体开发环境<\/em>/)
})

void test('站点产物包含品牌 logo、官网截图与海报资源', () => {
  const resources = [
    'logo.svg',
    'screens/1.jpg',
    'posters/poster-square.jpg',
    'posters/poster-community.jpg',
  ]
  for (const rel of resources) {
    assert.ok(existsSync(distFile(rel)), `缺少产物资源 ${rel}`)
  }
})

void test('专业版页独立提供介绍、对比与下载引导', () => {
  assert.match(proHtml, /专业版/)
  assert.match(proHtml, /Git 审查台/)
  assert.match(proHtml, /Github 代理/)
  assert.match(proHtml, /-pro\.apk/)
  assert.match(proHtml, /无广告/)
  assert.match(proHtml, /免费/)
  assert.match(proHtml, /为什么不开源/)
  assert.match(proHtml, /授权码/)
  assert.match(proHtml, /releases/)
})

void test('便携环境（PortableEnv）页独立展示规划中提示与返回官网入口', () => {
  assert.match(desktopHtml, /便携环境（PortableEnv）/)
  assert.match(desktopHtml, /规划中，敬请期待/)
  assert.match(desktopHtml, /href="index\.html"/)
  assert.match(desktopHtml, /class="brand-name"/)
})

void test('首页导航与页脚提供专业版入口并承诺无广告', () => {
  assert.match(indexHtml, /href="\/professional\.html"/)
  assert.match(indexHtml, /无广告/)
})

void test('隐私政策与用户服务协议产物保留正文章节', () => {
  assert.match(privacyHtml, /收集范围/)
  assert.match(privacyHtml, /撤回同意/)
  assert.match(agreementHtml, /源码许可协议/)
  assert.match(agreementHtml, /用户服务协议/)
})

void test('文档页顶部品牌与首页一致（竖排双语）', () => {
  for (const html of [privacyHtml, agreementHtml]) {
    assert.match(html, /class="brand-name"/)
    assert.match(html, />口袋环境</)
    assert.match(html, />PocketEnv</)
  }
})

void test('产物样式包含暗/明主题且 logo 不再按主题切换', () => {
  const cssHref = indexHtml.match(/<link[^>]*rel="stylesheet"[^>]*href="([^"]+)"/)?.[1]
  assert.ok(cssHref, '首页产物缺少样式表引用')
  const siteCss = readFileSync(distFile(cssHref.replace(/^\//, '')), 'utf8')

  assert.match(siteCss, /\.theme-switch/)
  assert.match(siteCss, /\.lang-switch,\.theme-switch/)
  assert.doesNotMatch(siteCss, /logo-on-(?:light|dark)/)
  assert.match(indexHtml, /<link rel="icon" type="image\/svg\+xml" href="\/logo\.svg">/)
  assert.doesNotMatch(indexHtml, /logo\/logo\.svg|logo-inverse\.svg/)
})

void test('对比页产物包含核心产品、PocketEnv 高亮与导航入口', () => {
  for (const name of ['DSHA', 'MobileHarness', 'Termux', 'FlyEnv', 'Acode', 'Github Codespaces', 'Dev Containers']) {
    assert.match(compareHtml, new RegExp(name), `缺 ${name}`)
  }
  assert.match(compareHtml, /compare\/(this|pocketenv)/i)
  assert.match(compareHtml, /class="compare"/)
  assert.match(compareHtml, /横向滑动/)
  assert.doesNotMatch(compareHtml, /1Panel|宝塔/)
})

void test('导航与页脚提供对比入口', () => {
  for (const html of [indexHtml, compareHtml]) {
    assert.match(html, /href="\/compare\.html"/)
  }
  assert.match(indexHtml, /对比/)
})
