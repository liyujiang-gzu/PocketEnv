import test from 'node:test'
import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const siteRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const indexHtml = readFileSync(resolve(siteRoot, 'dist/index.html'), 'utf8')
const privacyHtml = readFileSync(resolve(siteRoot, 'dist/privacy.html'), 'utf8')
const agreementHtml = readFileSync(resolve(siteRoot, 'dist/agreement.html'), 'utf8')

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

void test('首页顶部导航操作区由语言与主题偏好切换构成', () => {
  const nav = extractNavActions(indexHtml)

  assert.match(nav, /class="lang-switch"/)
  assert.match(nav, /class="theme-switch"[^>]*aria-label="主题"/)
  assert.doesNotMatch(nav, /<a\b/)
  const groups = nav.match(/class="(?:lang-switch|theme-switch)"/g) ?? []
  assert.equal(groups.length, 2)

  const darkButton = nav.match(/<button[^>]*data-theme-choice="dark"[^>]*>/)
  const lightButton = nav.match(/<button[^>]*data-theme-choice="light"[^>]*>/)
  assert.ok(darkButton, '缺少暗色主题按钮')
  assert.ok(lightButton, '缺少明亮主题按钮')
  assert.match(darkButton[0], /aria-pressed="true"/)
  assert.match(lightButton[0], /aria-pressed="false"/)
  assert.match(nav, />\s*暗\s*<\/button>/)
  assert.match(nav, />\s*明\s*<\/button>/)
})

void test('首页默认渲染中文产品介绍与下载入口', () => {
  assert.match(indexHtml, /码云下载/)
  assert.match(indexHtml, /GitHub 下载/)
  assert.match(indexHtml, /手机上<em>完整的智能体开发环境<\/em>/)
})

void test('站点产物包含品牌 logo、官网截图与海报资源', () => {
  const resources = [
    'logo/logo.svg',
    'logo/logo-inverse.svg',
    'screens/1.jpg',
    'posters/poster-square.jpg',
    'posters/poster-community.jpg',
  ]
  for (const rel of resources) {
    assert.ok(existsSync(distFile(rel)), `缺少产物资源 ${rel}`)
  }
})

void test('隐私政策与用户服务协议产物保留正文章节', () => {
  assert.match(privacyHtml, /收集范围/)
  assert.match(privacyHtml, /撤回同意/)
  assert.match(agreementHtml, /源码许可协议/)
  assert.match(agreementHtml, /用户服务协议/)
})

void test('产物样式包含暗/明主题与双 logo 规则', () => {
  const cssHref = indexHtml.match(/<link[^>]*rel="stylesheet"[^>]*href="([^"]+)"/)?.[1]
  assert.ok(cssHref, '首页产物缺少样式表引用')
  const siteCss = readFileSync(distFile(cssHref.replace(/^\//, '')), 'utf8')

  assert.match(siteCss, /\.theme-switch/)
  assert.match(siteCss, /\.lang-switch,\.theme-switch/)
  assert.match(siteCss, /logo-on-light/)
  assert.match(siteCss, /\[data-theme=light\] \.logo-on-dark\{display:none\}/)
})
